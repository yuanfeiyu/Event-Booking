package com.campus.activities.activity;

import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.campus.activities.AttendanceSummary;
import com.campus.activities.activity.ActivityAccess.LockedActivity;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ActivityRepository implements ActivityAccess {

    private static final String SELECT_ACTIVITY = """
            SELECT a.id, a.public_id, a.type_id, t.name AS type_name, a.title, a.description, a.venue,
                   a.starts_at, a.ends_at, a.registration_deadline, a.capacity, a.published_at, a.deleted,
                   a.live_url, a.attachment_name, a.cover_type,
                   (SELECT COUNT(*) FROM activity_registrations r WHERE r.activity_id = a.id) AS registration_count
            FROM activities a
            JOIN activity_types t ON t.id = a.type_id
            """;

    private static final String PUBLISHED = "a.published_at IS NOT NULL";
    private static final String NOT_DELETED = "a.deleted = FALSE";
    private static final String PUBLISHED_BY_PUBLIC_ID = "WHERE a.public_id = :publicId AND " + PUBLISHED;
    private static final String PUBLIC_ACTIVITY = PUBLISHED_BY_PUBLIC_ID + " AND " + NOT_DELETED;

    private static final RowMapper<Activity> ACTIVITY_ROW = (row, rowNumber) -> new Activity(
            row.getLong("id"),
            row.getString("public_id"),
            row.getLong("type_id"),
            row.getString("type_name"),
            row.getString("title"),
            row.getString("description"),
            row.getString("venue"),
            row.getObject("starts_at", LocalDateTime.class),
            row.getObject("ends_at", LocalDateTime.class),
            row.getObject("registration_deadline", LocalDateTime.class),
            row.getInt("capacity"),
            row.getLong("registration_count"),
            row.getObject("published_at", LocalDateTime.class),
            row.getBoolean("deleted"),
            row.getString("live_url"),
            row.getString("attachment_name"), row.getString("cover_type") != null);

    private static final String SELECT_LOCKED_ACTIVITY = """
            SELECT a.id, a.starts_at, a.ends_at, a.registration_deadline, a.capacity
            FROM activities a
            """;

    private static final RowMapper<LockedActivity> LOCKED_ACTIVITY_ROW = (row, number) -> new LockedActivity(
            row.getLong("id"),
            row.getObject("starts_at", LocalDateTime.class),
            row.getObject("ends_at", LocalDateTime.class),
            row.getObject("registration_deadline", LocalDateTime.class),
            row.getInt("capacity"));

    private final JdbcClient database;

    ActivityRepository(JdbcClient database) {
        this.database = database;
    }

    List<Activity> list() {
        return database.sql(SELECT_ACTIVITY + "WHERE " + NOT_DELETED + " ORDER BY a.id DESC")
                .query(ACTIVITY_ROW).list();
    }

    Optional<Activity> find(long id) {
        return database.sql(SELECT_ACTIVITY + "WHERE a.id = :id")
                .param("id", id)
                .query(ACTIVITY_ROW)
                .optional();
    }

    @Override
    public Optional<Activity> findPublished(String publicId) {
        return database.sql(SELECT_ACTIVITY + PUBLIC_ACTIVITY)
                .param("publicId", publicId)
                .query(ACTIVITY_ROW)
                .optional();
    }

    Optional<ActivityMaterials.Attachment> findPublishedAttachment(String publicId) {
        return database.sql("SELECT a.attachment_name, a.attachment_content FROM activities a "
                        + PUBLIC_ACTIVITY + " AND a.attachment_name IS NOT NULL")
                .param("publicId", publicId)
                .query((row, number) -> new ActivityMaterials.Attachment(
                        row.getString("attachment_name"), row.getBytes("attachment_content")))
                .optional();
    }

    // Only an already accepted submission may render its receipt after a concurrent deletion.
    @Override
    public Optional<Activity> findPublishedForReceipt(String publicId) {
        return database.sql(SELECT_ACTIVITY + PUBLISHED_BY_PUBLIC_ID)
                .param("publicId", publicId)
                .query(ACTIVITY_ROW)
                .optional();
    }

    @Override
    public Optional<String> findPublishedPublicId(long id) {
        return database.sql("SELECT a.public_id FROM activities a WHERE a.id = :id AND " + PUBLISHED
                + " AND " + NOT_DELETED)
                .param("id", id)
                .query(String.class)
                .optional();
    }

    @Override
    public Optional<PublishedAttendance> publishedAttendance(long id) {
        return database.sql("""
                SELECT a.title, a.public_id, a.starts_at, a.ends_at,
                       COUNT(r.id) AS registered, COUNT(s.registration_id) AS attended
                FROM activities a
                LEFT JOIN activity_registrations r ON a.id = r.activity_id
                LEFT JOIN activity_attendances s ON r.id = s.registration_id
                WHERE a.id = :id AND\s""" + PUBLISHED + " AND " + NOT_DELETED + " GROUP BY a.id")
                .param("id", id)
                .query((row, n) -> new PublishedAttendance(row.getString("title"), row.getString("public_id"),
                        row.getObject("starts_at", LocalDateTime.class), row.getObject("ends_at", LocalDateTime.class),
                        new AttendanceSummary(row.getLong("registered"), row.getLong("attended"))))
                .optional();
    }

    @Override
    public Optional<LockedActivity> lockPublishedActivity(String publicId) {
        return database.sql(SELECT_LOCKED_ACTIVITY + PUBLIC_ACTIVITY + " FOR UPDATE")
                .param("publicId", publicId)
                .query(LOCKED_ACTIVITY_ROW)
                .optional();
    }

    Optional<LockedActivity> lockForEdit(long id) {
        return database.sql(SELECT_LOCKED_ACTIVITY + "WHERE a.id = :id AND " + NOT_DELETED + " FOR UPDATE")
                .param("id", id)
                .query(LOCKED_ACTIVITY_ROW)
                .optional();
    }

    Optional<Activity> findActive(long id) {
        return find(id).filter(activity -> !activity.deleted());
    }

    @Override
    public long registrationCount(long activityId) {
        return database.sql("SELECT COUNT(*) FROM activity_registrations WHERE activity_id = :activityId")
                .param("activityId", activityId)
                .query(Long.class)
                .single();
    }

    boolean hasAttendance(long id) {
        return database.sql("""
                SELECT EXISTS (
                    SELECT 1
                    FROM activity_registrations r
                    JOIN activity_attendances s ON s.registration_id = r.id
                    WHERE r.activity_id = :id
                )
                """)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    List<ActivityType> types() {
        return database.sql("SELECT id, name FROM activity_types ORDER BY id")
                .query((row, number) -> new ActivityType(row.getLong("id"), row.getString("name")))
                .list();
    }

    Optional<ActivityMaterials.Cover> cover(long id, boolean publishedOnly) {
        return database.sql("""
                SELECT cover_type, cover_content FROM activities
                WHERE id = :id AND deleted = FALSE AND cover_type IS NOT NULL
                  AND (:publishedOnly = FALSE OR published_at IS NOT NULL)
                """).param("id", id).param("publishedOnly", publishedOnly)
                .query((rs, n) -> new ActivityMaterials.Cover(rs.getString(1), rs.getBytes(2))).optional();
    }

    void create(ActivityDetails details, ActivityMaterials materials) {
        var insert = database.sql("""
                INSERT INTO activities (
                    public_id, type_id, title, description, venue, starts_at, ends_at, registration_deadline, capacity,
                    live_url, attachment_name, attachment_content, cover_type, cover_content
                ) VALUES (
                    :publicId, :typeId, :title, :description, :venue, :startsAt, :endsAt, :deadline, :capacity,
                    :liveUrl, :attachmentName, :attachmentContent, :coverType, :coverContent
                )
                """)
                .param("publicId", UUID.randomUUID().toString());
        bindMaterials(bindDetails(insert, details), materials).update();
    }

    void update(long id, ActivityDetails details, ActivityMaterials materials) {
        var statement = database.sql("""
                UPDATE activities
                SET type_id = :typeId, title = :title, description = :description, venue = :venue,
                    starts_at = :startsAt, ends_at = :endsAt, registration_deadline = :deadline, capacity = :capacity,
                    live_url = CASE WHEN :changeLiveUrl THEN :liveUrl ELSE live_url END,
                    cover_type = CASE WHEN :changeCover THEN :coverType ELSE cover_type END,
                    cover_content = CASE WHEN :changeCover THEN :coverContent ELSE cover_content END,
                    attachment_name = CASE WHEN :changeAttachment THEN :attachmentName ELSE attachment_name END,
                    attachment_content = CASE WHEN :changeAttachment THEN :attachmentContent ELSE attachment_content END
                WHERE id = :id
                """)
                .param("id", id)
                .param("changeLiveUrl", materials.submittedLiveUrl() != null)
                .param("changeCover", materials.changesCover())
                .param("changeAttachment", materials.changesAttachment());
        bindMaterials(bindDetails(statement, details), materials).update();
    }

    private JdbcClient.StatementSpec bindMaterials(JdbcClient.StatementSpec statement, ActivityMaterials materials) {
        var replacement = materials.replacement();
        var cover = materials.cover();
        return statement.param("coverType", cover == null ? null : cover.type(), Types.VARCHAR)
                .param("coverContent", cover == null ? null : cover.content(), Types.BLOB)
                .param("liveUrl", materials.liveUrlToStore(), Types.VARCHAR)
                .param("attachmentName", replacement == null ? null : replacement.name(), Types.VARCHAR)
                .param("attachmentContent", replacement == null ? null : replacement.content(), Types.BLOB);
    }

    private JdbcClient.StatementSpec bindDetails(JdbcClient.StatementSpec statement, ActivityDetails details) {
        return statement.param("typeId", details.typeId())
                .param("title", details.title())
                .param("description", details.description())
                .param("venue", details.venue())
                .param("startsAt", details.schedule().startsAt())
                .param("endsAt", details.schedule().endsAt())
                .param("deadline", details.schedule().registrationDeadline())
                .param("capacity", details.capacity());
    }

    boolean publish(long id, LocalDateTime time) {
        return database.sql("""
                UPDATE activities
                SET published_at = :time
                WHERE id = :id AND deleted = FALSE AND published_at IS NULL AND registration_deadline > :time
                """)
                .param("id", id)
                .param("time", time)
                .update() == 1;
    }

    boolean markDeleted(long id) {
        // The update takes the same activity row lock used for editing, registration and attendance.
        return database.sql("UPDATE activities SET deleted = TRUE WHERE id = :id AND deleted = FALSE")
                .param("id", id)
                .update() == 1;
    }

    record ActivityType(long id, String name) {}
}
