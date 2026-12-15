package com.campus.activities.activity;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

import com.campus.activities.testing.MySqlWebTest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class ActivityMaterialsWebTest {

    private static final String LIST = "/admin/activities";
    private static final String LIVE_URL = "https://example.test/live";
    private static final byte[] HANDOUT = "校园活动资料".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc web;

    @Autowired
    private JdbcClient database;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setTime() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-10T03:00:00Z"));
    }

    @Test
    void publishesTheConfiguredLiveLinkAndOriginalFileOnThePublicPoster() throws Exception {
        web.perform(get(LIST + "/new").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                .andExpect(content().string(containsString("直播链接")));
        var activity = createAndPublish(LIVE_URL, file("活动资料.txt", HANDOUT));
        assertThat(poster(activity)).contains("href=\"" + LIVE_URL + "\"", "打开直播链接", "活动资料.txt");
        assertDownload(activity, "活动资料.txt", HANDOUT);
    }

    @Test
    void aBrowserCanSubmitAnEmptyUploadAndPublishWithoutMaterials() throws Exception {
        var activity = createAndPublish("", file("", new byte[0]));
        assertThat(poster(activity)).doesNotContain("<h2>活动材料</h2>", "打开直播链接", activity.attachment());
        web.perform(get(activity.attachment())).andExpect(status().isNotFound());
    }

    @Test
    void preservesInternationalizedLinksForTheBrowserToResolve() throws Exception {
        String live = "https://例子.测试:8443/直播%2F房间?name=%E5%AD%A6";
        var activity = createAndPublish(live, null);
        assertThat(poster(activity)).contains("href=\"" + live + "\"");

        String replacement = "https://faß.de/live";
        web.perform(form(activity.edit(), activity.title()).param("liveUrl", replacement))
                .andExpect(redirectedUrl(activity.details()));
        assertThat(poster(activity)).contains("href=\"" + replacement + "\"");
    }

    @Test
    void thePosterShowsOnlyTheConfiguredMaterial() throws Exception {
        var linkOnly = createAndPublish(LIVE_URL, null);
        assertThat(poster(linkOnly)).contains("打开直播链接").doesNotContain(linkOnly.attachment());
        web.perform(get(linkOnly.attachment())).andExpect(status().isNotFound());

        var attachmentOnly = createAndPublish(null, file("资料.txt", HANDOUT));
        assertThat(poster(attachmentOnly)).doesNotContain("打开直播链接");
        assertDownload(attachmentOnly, "资料.txt", HANDOUT);
    }

    @Test
    void theSamePosterKeepsReplacesAndClearsMaterialsAsRequested() throws Exception {
        var activity = createAndPublish(LIVE_URL, file("原资料.txt", HANDOUT));
        web.perform(get(activity.edit()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("当前附件：原资料.txt")))
                .andExpect(content().string(containsString(LIVE_URL)));

        web.perform(form(activity.edit(), activity.title())).andExpect(redirectedUrl(activity.details()));
        assertThat(poster(activity)).contains(LIVE_URL);
        assertDownload(activity, "原资料.txt", HANDOUT);

        String replacementUrl = "http://example.test/new-feed";
        web.perform(form(activity.edit(), activity.title()).param("liveUrl", " " + replacementUrl + " "))
                .andExpect(redirectedUrl(activity.details()));
        assertThat(poster(activity)).contains(replacementUrl).doesNotContain(LIVE_URL);
        assertDownload(activity, "原资料.txt", HANDOUT);

        byte[] replacement = "改版后的活动资料".getBytes(StandardCharsets.UTF_8);
        web.perform(form(activity.edit(), activity.title()).file(file("新版资料.txt", replacement)))
                .andExpect(redirectedUrl(activity.details()));
        assertThat(poster(activity)).contains(replacementUrl).doesNotContain("原资料.txt");
        assertDownload(activity, "新版资料.txt", replacement);

        web.perform(form(activity.edit(), activity.title()).param("liveUrl", "").param("removeAttachment", "true"))
                .andExpect(redirectedUrl(activity.details()));
        assertThat(poster(activity)).doesNotContain(replacementUrl, "新版资料.txt", "<h2>活动材料</h2>");
        web.perform(get(activity.attachment())).andExpect(status().isNotFound());
    }

    @Test
    void invalidChangesLeaveBothPublishedMaterialsIntact() throws Exception {
        var activity = createAndPublish(LIVE_URL, file("资料.txt", HANDOUT));

        for (String invalid : new String[] {"javascript:alert(1)", "//example.test/live",
                "https://user@example.test/", "https://user@例子.测试/live"}) {
            web.perform(form(activity.edit(), activity.title()).file(file("不应保存.txt", HANDOUT))
                            .param("liveUrl", invalid))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("请输入完整的 HTTP 或 HTTPS 直播链接")));
        }

        web.perform(form(activity.edit(), activity.title()).file(file("替换冲突.txt", HANDOUT))
                        .param("removeAttachment", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("请在替换附件与移除附件中选择一项")));
        web.perform(form(activity.edit(), activity.title()).file(file("超限.txt", new byte[5 * 1024 * 1024 + 1]))
                        .param("liveUrl", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("不超过 5 MB")));
        assertThat(poster(activity)).contains(LIVE_URL);
        assertDownload(activity, "资料.txt", HANDOUT);
    }

    @Test
    void aKnownDraftAttachmentBecomesPublicOnlyAfterPublication() throws Exception {
        String title = "材料草稿-" + UUID.randomUUID();
        String details = createDraft(title, null, file("草稿资料.txt", HANDOUT));
        String publicId = database.sql("SELECT public_id FROM activities WHERE title = :title")
                .param("title", title).query(String.class).single();
        var activity = new ActivityLinks(title, details, "/activities/" + publicId);
        web.perform(get(activity.poster())).andExpect(status().isNotFound());
        web.perform(get(activity.attachment())).andExpect(status().isNotFound());

        web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(LIST));
        assertDownload(activity, "草稿资料.txt", HANDOUT);
    }

    @Test
    void theDownloadUsesTheBasenameAndStopsWorkingAfterDeletion() throws Exception {
        var activity = createAndPublish(null, file("private/folder/公开资料.txt", HANDOUT));
        assertThat(poster(activity)).doesNotContain("private/folder");
        assertDownload(activity, "公开资料.txt", HANDOUT);
        web.perform(post(activity.details() + "/delete").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(activity.details()));
        web.perform(get(activity.attachment())).andExpect(status().isNotFound());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void coverAndAttachmentCanBePreviewedReplacedAndRemovedIndependently() throws Exception {
        String title = "封面测试-" + UUID.randomUUID();
        byte[] webp = java.util.Base64.getDecoder().decode(
                "UklGRjoAAABXRUJQVlA4IC4AAACQAQCdASoQAAkAAUAmJaACdLoAA5gA/vtV4/+lwf/S4P/pcH/pcH8bss4bpAAA");
        var cover = new MockMultipartFile("cover", "封面.webp", "image/webp", webp);
        String preview = web.perform(form(LIST + "/preview", title).file(cover))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(preview).contains("海报预览", title, "data:image/webp").doesNotContain("/registration/");
        web.perform(form(LIST, title).file(new MockMultipartFile("cover", "错误.png", "image/png", HANDOUT)))
                .andExpect(content().string(containsString("JPG、PNG 或 WebP")));
        web.perform(form(LIST, title).file(cover).file(file("资料.txt", HANDOUT))).andExpect(redirectedUrl(LIST));
        String details = linkIn(activityRow(title), LIST + "/");
        web.perform(get(details + "/preview")).andExpect(status().is3xxRedirection());
        web.perform(get(details + "/preview").with(user("admin").roles("ADMIN")))
                .andExpect(content().string(containsString("海报预览")));
        web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()));
        var activity = new ActivityLinks(title, details, linkIn(activityRow(title), "/activities/"));
        web.perform(get(activity.poster() + "/cover")).andExpect(content().bytes(webp));
        for (String format : new String[]{"png", "jpg"}) {
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 9, 1), format, bytes);
            web.perform(form(activity.edit(), title).file(new MockMultipartFile("cover", "test." + format,
                    "image/" + format, bytes.toByteArray()))).andExpect(redirectedUrl(details));
            web.perform(get(activity.poster() + "/cover")).andExpect(content().bytes(bytes.toByteArray()));
        }
        web.perform(form(activity.edit(), title).param("removeCover", "true")).andExpect(redirectedUrl(details));
        web.perform(get(activity.poster() + "/cover")).andExpect(status().isNotFound());
        assertDownload(activity, "资料.txt", HANDOUT);
    }

    private ActivityLinks createAndPublish(String liveUrl, MockMultipartFile attachment) throws Exception {
        String title = "活动材料-" + UUID.randomUUID();
        String details = createDraft(title, liveUrl, attachment);
        web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(LIST));
        return new ActivityLinks(title, details, linkIn(activityRow(title), "/activities/"));
    }

    private String createDraft(String title, String liveUrl, MockMultipartFile attachment) throws Exception {
        var create = form(LIST, title);
        if (liveUrl != null) {
            create.param("liveUrl", liveUrl);
        }
        if (attachment != null) {
            create.file(attachment);
        }
        web.perform(create).andExpect(redirectedUrl(LIST));
        return linkIn(activityRow(title), LIST + "/");
    }

    private MockMultipartHttpServletRequestBuilder form(String path, String title) {
        var form = multipart(path);
        form.with(user("admin").roles("ADMIN")).with(csrf())
                .param("title", title).param("typeId", "1").param("description", "材料验收")
                .param("venue", "校内报告厅").param("capacity", "5")
                .param("startsAt", "2026-12-10T14:00").param("endsAt", "2026-12-10T16:00")
                .param("registrationDeadline", "2026-12-10T12:15");
        return form;
    }

    private MockMultipartFile file(String filename, byte[] bytes) {
        return new MockMultipartFile("attachment", filename, "text/plain", bytes);
    }

    private String poster(ActivityLinks activity) throws Exception {
        return web.perform(get(activity.poster())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private void assertDownload(ActivityLinks activity, String name, byte[] expected) throws Exception {
        String path = linkIn(poster(activity), activity.poster() + "/attachment");
        var response = web.perform(get(path)).andExpect(status().isOk())
                .andExpect(content().contentType("application/octet-stream"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(expected)).andReturn().getResponse();
        var disposition = ContentDisposition.parse(response.getHeader("Content-Disposition"));
        assertThat(disposition.isAttachment()).isTrue();
        assertThat(disposition.getFilename()).isEqualTo(name);
    }

    private String activityRow(String title) throws Exception {
        String list = web.perform(get(LIST).param("title", title).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return Pattern.compile("<tr>.*?</tr>", Pattern.DOTALL).matcher(list).results()
                .map(match -> match.group()).filter(row -> row.contains(title)).findFirst().orElseThrow();
    }

    private String linkIn(String html, String prefix) {
        var link = Pattern.compile("href=\"(" + Pattern.quote(prefix) + "[^\"]*)\"").matcher(html);
        assertThat(link.find()).isTrue();
        return link.group(1);
    }

    private record ActivityLinks(String title, String details, String poster) {
        String edit() {
            return details + "/edit";
        }

        String attachment() {
            return poster + "/attachment";
        }
    }
}
