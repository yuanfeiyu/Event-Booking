package com.campus.activities.activity;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

import com.campus.activities.testing.MySqlWebTest;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class ActivityListFilteringWebTest {

    private final String group = UUID.randomUUID().toString();

    private static final String LIST = "/admin/activities";

    @Autowired
    private MockMvc web;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setTime() {
        at("2026-12-19T03:00:00Z");
    }

    @Test
    void combinesAllThreeConditionsAndClearsThemThroughTheList() throws Exception {
        String match = fixtureTitle("组合筛选符合项");
        String wrongStatus = fixtureTitle("组合筛选状态不同");
        String wrongType = fixtureTitle("组合筛选类型不同");
        String wrongDate = fixtureTitle("组合筛选日期不同");
        create(match, 1, "2026-12-21T00:15", true);
        create(wrongStatus, 1, "2026-12-21T00:15", false);
        create(wrongType, 2, "2026-12-21T00:15", true);
        create(wrongDate, 1, "2026-12-22T00:15", true);

        at("2026-12-20T03:00:00Z");
        String filtered = list(get(LIST).param("title", group).param("status", "OPEN").param("typeId", "1")
                .param("fromDate", "2026-12-21").param("toDate", "2026-12-21"));
        assertThat(activityRow(filtered, match)).contains("报名中", "2026年12月19日 11:00");
        assertThat(filtered)
                .contains("value=\"OPEN\" selected=\"selected\"", "value=\"1\" selected=\"selected\"",
                        "name=\"fromDate\" value=\"2026-12-21\"", "name=\"toDate\" value=\"2026-12-21\"",
                        "href=\"/admin/activities\">清除筛选</a>")
                .doesNotContain(wrongStatus, wrongType, wrongDate);
        assertThat(list(get(LIST).param("title", group))).contains(match, wrongStatus, wrongType, wrongDate);
    }

    @Test
    void filtersEveryStatusAtTheSameBoundariesAsTheListLabels() throws Exception {
        String draft = fixtureTitle("单项状态未发布");
        String open = fixtureTitle("单项状态报名中");
        String closed = fixtureTitle("单项状态截止边界");
        String ended = fixtureTitle("单项状态结束边界");
        create(draft, 2, "2026-12-23T13:00", false);
        create(open, 2, "2026-12-23T13:00", true);
        create(closed, 2, "2026-12-22T13:00", true);
        create(ended, 2, "2026-12-22T10:00", true);

        at("2026-12-22T03:00:00Z");
        assertStatusFilter("DRAFT", draft, "未发布", open, closed, ended);
        assertStatusFilter("OPEN", open, "报名中", draft, closed, ended);
        assertStatusFilter("CLOSED", closed, "已截止", draft, open, ended);
        assertStatusFilter("ENDED", ended, "已结束", draft, open, closed);
    }

    @Test
    void filtersByTypeAndKeepsDeletedActivitiesOutOfTheResults() throws Exception {
        String matching = fixtureTitle("单项类型符合项");
        String otherType = fixtureTitle("单项类型不同");
        String deleted = fixtureTitle("单项类型已删除");
        create(matching, 3, "2026-12-21T13:00", false);
        create(otherType, 4, "2026-12-21T13:00", false);
        String deletedDetails = create(deleted, 3, "2026-12-21T13:00", false);
        web.perform(post(deletedDetails + "/delete").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(deletedDetails));

        assertThat(list(get(LIST).param("title", group).param("status", "").param("typeId", "3").param("fromDate", "").param("toDate", "")))
                .contains(matching).doesNotContain(otherType, deleted);
    }

    @Test
    void filtersByShanghaiStartDateIncludingBothEndsOfTheRange() throws Exception {
        String overnightFromPreviousDay = fixtureTitle("日期范围前一天跨夜");
        String midnight = fixtureTitle("日期范围起点午夜");
        String late = fixtureTitle("日期范围终点最后一秒");
        String nextDay = fixtureTitle("日期范围后一天午夜");
        create(overnightFromPreviousDay, 1, "2026-12-20T23:45", true);
        create(midnight, 1, "2026-12-21T00:00", true);
        create(late, 1, "2026-12-22T23:59:59.999999", true);
        create(nextDay, 1, "2026-12-23T00:00", true);

        String range = list(get(LIST).param("title", group).param("fromDate", "2026-12-21").param("toDate", "2026-12-22"));
        assertThat(activityRow(range, midnight)).contains("2026年12月21日", "2026年12月19日 11:00");
        assertThat(range).contains(late).doesNotContain(overnightFromPreviousDay, nextDay);
        assertThat(list(get(LIST).param("title", group).param("fromDate", "2026-12-23")))
                .contains(nextDay).doesNotContain(overnightFromPreviousDay, midnight, late);
        assertThat(list(get(LIST).param("title", group).param("toDate", "2026-12-20")))
                .contains(overnightFromPreviousDay).doesNotContain(midnight, late, nextDay);
        assertThat(list(get(LIST).param("title", group).param("fromDate", "2026-12-19").param("toDate", "2026-12-19")))
                .doesNotContain(overnightFromPreviousDay, midnight, late, nextDay);
    }

    @Test
    void filteredListRequiresLoginAndExplainsWhenNothingMatches() throws Exception {
        web.perform(get(LIST).param("status", "DRAFT")).andExpect(status().is3xxRedirection());
        assertThat(list(get(LIST).param("typeId", "4").param("fromDate", "2099-01-01")))
                .contains("没有符合筛选条件的活动", "清除筛选")
                .doesNotContain("还没有活动", "创建第一场活动", "aria-label=\"活动列表\"");
    }

    @Test
    void malformedConditionsAndReversedDatesKeepTheFilterPageUsable() throws Exception {
        assertThat(list(get(LIST).param("fromDate", "2026-12-22").param("toDate", "2026-12-21")))
                .contains("结束日期不能早于开始日期", "清除筛选")
                .doesNotContain("没有符合筛选条件的活动");
        assertThat(list(get(LIST).param("status", "UNKNOWN").param("typeId", "wrong").param("fromDate", "invalid")
                .param("toDate", "2026-02-30")))
                .contains("请选择有效的活动状态", "请选择有效的活动类型", "请输入有效的开始日期", "请输入有效的结束日期")
                .doesNotContain("没有符合筛选条件的活动", "创建第一场活动");
        assertThat(list(get(LIST).param("typeId", "99999"))).contains("请选择有效的活动类型");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void nameAndDatesNarrowResultsBeforeSortingAndPaging() throws Exception {
        String prefix = fixtureTitle("分页");
        for (int i = 1; i <= 11; i++) {
            LocalDateTime start = LocalDateTime.parse("2027-01-01T09:00").plusDays(i);
            web.perform(post(LIST).with(user("admin").roles("ADMIN")).with(csrf())
                    .param("title", prefix + "-" + i + "场").param("typeId", "1").param("description", "分页")
                    .param("venue", "礼堂").param("capacity", "5").param("startsAt", start.toString())
                    .param("endsAt", start.plusHours(1).toString()).param("registrationDeadline", start.toString()))
                    .andExpect(redirectedUrl(LIST));
        }
        String first = list(get(LIST).param("title", prefix).param("status", "DRAFT").param("typeId", "1")
                .param("fromDate", "2027-01-02").param("toDate", "2027-01-12"));
        assertThat(first).containsSubsequence(prefix + "-11场", prefix + "-2场").doesNotContain(prefix + "-1场");
        assertThat(list(get(LIST).param("title", prefix).param("page", "2")))
                .contains(prefix + "-1场").doesNotContain(prefix + "-2场");
    }

    private void assertStatusFilter(String status, String title, String label, String... excluded) throws Exception {
        String filtered = list(get(LIST).param("title", group).param("status", status));
        assertThat(activityRow(filtered, title)).contains(label);
        assertThat(filtered).doesNotContain(excluded);
    }

    private String activityRow(String page, String title) {
        return Pattern.compile("<tr>.*?</tr>", Pattern.DOTALL).matcher(page).results()
                .map(match -> match.group()).filter(html -> html.contains(title)).findFirst().orElseThrow();
    }

    private String list(MockHttpServletRequestBuilder request) throws Exception {
        return web.perform(request.with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String fixtureTitle(String label) {
        return label + "-" + group;
    }

    private String create(String title, int type, String startsAt, boolean published) throws Exception {
        LocalDateTime starts = LocalDateTime.parse(startsAt);
        web.perform(post(LIST).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", title).param("typeId", String.valueOf(type)).param("description", "筛选验收")
                        .param("venue", "校内报告厅").param("capacity", "5")
                        .param("startsAt", starts.toString()).param("endsAt", starts.plusHours(1).toString())
                        .param("registrationDeadline", starts.minusHours(2).toString()))
                .andExpect(redirectedUrl(LIST));
        String row = activityRow(list(get(LIST).param("title", title)), title);
        var link = Pattern.compile("href=\"(/admin/activities/\\d+)\"").matcher(row);
        assertThat(link.find()).isTrue();
        String details = link.group(1);
        if (published) {
            web.perform(post(details + "/publish").with(user("admin").roles("ADMIN")).with(csrf()))
                    .andExpect(redirectedUrl(LIST));
        }
        return details;
    }

    private void at(String time) {
        when(clock.instant()).thenReturn(Instant.parse(time));
    }
}
