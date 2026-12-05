package com.campus.activities;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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

@SpringBootTest(properties = {
    "spring.datasource.url=${ACTIVITY_TEST_DB_URL}",
    "spring.datasource.username=${ACTIVITY_TEST_DB_USER}",
    "spring.datasource.password=${ACTIVITY_TEST_DB_PASSWORD}",
    "app.admin.username=admin",
    "app.admin.password=LocalTest01!-Admin",
    "app.public-base-url=http://campus.test:8080"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ACTIVITY_TEST_DB_URL", matches = ".+")
class ActivityListFilteringWebTest {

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
        String match = "组合筛选符合项";
        String wrongStatus = "组合筛选状态不同";
        String wrongType = "组合筛选类型不同";
        String wrongDate = "组合筛选日期不同";
        create(match, 1, "2026-12-21T00:15", true);
        create(wrongStatus, 1, "2026-12-21T00:15", false);
        create(wrongType, 2, "2026-12-21T00:15", true);
        create(wrongDate, 1, "2026-12-22T00:15", true);

        at("2026-12-20T03:00:00Z");
        assertThat(list(get(LIST).param("status", "OPEN").param("typeId", "1")
                .param("fromDate", "2026-12-21").param("toDate", "2026-12-21")))
                .contains(match, "报名中", "2026年12月19日 11:00",
                        "value=\"OPEN\" selected=\"selected\"", "value=\"1\" selected=\"selected\"",
                        "name=\"fromDate\" value=\"2026-12-21\"", "name=\"toDate\" value=\"2026-12-21\"",
                        "href=\"/admin/activities\">清除筛选</a>")
                .doesNotContain(wrongStatus, wrongType, wrongDate);
        assertThat(list(get(LIST))).contains(match, wrongStatus, wrongType, wrongDate);
    }

    @Test
    void filtersEveryStatusAtTheSameBoundariesAsTheListLabels() throws Exception {
        String draft = "单项状态未发布";
        String open = "单项状态报名中";
        String closed = "单项状态截止边界";
        String ended = "单项状态结束边界";
        create(draft, 2, "2026-12-23T13:00", false);
        create(open, 2, "2026-12-23T13:00", true);
        create(closed, 2, "2026-12-22T13:00", true);
        create(ended, 2, "2026-12-22T10:00", true);

        at("2026-12-22T03:00:00Z");
        assertThat(list(get(LIST).param("status", "DRAFT")))
                .contains(draft).doesNotContain(open, closed, ended);
        assertThat(list(get(LIST).param("status", "OPEN")))
                .contains(open).doesNotContain(draft, closed, ended);
        assertThat(list(get(LIST).param("status", "CLOSED")))
                .contains(closed).doesNotContain(draft, open, ended);
        assertThat(list(get(LIST).param("status", "ENDED")))
                .contains(ended).doesNotContain(draft, open, closed);
    }

    @Test
    void filtersByTypeAndKeepsDeletedActivitiesOutOfTheResults() throws Exception {
        String matching = "单项类型符合项";
        String otherType = "单项类型不同";
        String deleted = "单项类型已删除";
        create(matching, 3, "2026-12-21T13:00", false);
        create(otherType, 4, "2026-12-21T13:00", false);
        String deletedDetails = create(deleted, 3, "2026-12-21T13:00", false);
        web.perform(post(deletedDetails + "/delete").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(redirectedUrl(deletedDetails));

        assertThat(list(get(LIST).param("status", "").param("typeId", "3").param("fromDate", "").param("toDate", "")))
                .contains(matching).doesNotContain(otherType, deleted);
    }

    @Test
    void filtersByShanghaiStartDateIncludingBothEndsOfTheRange() throws Exception {
        String overnightFromPreviousDay = "日期范围前一天跨夜";
        String midnight = "日期范围起点午夜";
        String late = "日期范围终点最后一秒";
        String nextDay = "日期范围后一天午夜";
        create(overnightFromPreviousDay, 1, "2026-12-20T23:45", true);
        create(midnight, 1, "2026-12-21T00:00", true);
        create(late, 1, "2026-12-22T23:59:59.999999", true);
        create(nextDay, 1, "2026-12-23T00:00", true);

        assertThat(list(get(LIST).param("fromDate", "2026-12-21").param("toDate", "2026-12-22")))
                .contains(midnight, late, "2026年12月19日 11:00")
                .doesNotContain(overnightFromPreviousDay, nextDay);
        assertThat(list(get(LIST).param("fromDate", "2026-12-23")))
                .contains(nextDay).doesNotContain(overnightFromPreviousDay, midnight, late);
        assertThat(list(get(LIST).param("toDate", "2026-12-20")))
                .contains(overnightFromPreviousDay).doesNotContain(midnight, late, nextDay);
        assertThat(list(get(LIST).param("fromDate", "2026-12-19").param("toDate", "2026-12-19")))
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

    private String list(MockHttpServletRequestBuilder request) throws Exception {
        return web.perform(request.with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String create(String title, int type, String startsAt, boolean published) throws Exception {
        LocalDateTime starts = LocalDateTime.parse(startsAt);
        web.perform(post(LIST).with(user("admin").roles("ADMIN")).with(csrf())
                        .param("title", title).param("typeId", String.valueOf(type)).param("description", "筛选验收")
                        .param("venue", "校内报告厅").param("capacity", "5")
                        .param("startsAt", starts.toString()).param("endsAt", starts.plusHours(1).toString())
                        .param("registrationDeadline", starts.minusHours(2).toString()))
                .andExpect(redirectedUrl(LIST));
        String row = Pattern.compile("<tr>.*?</tr>", Pattern.DOTALL).matcher(list(get(LIST))).results()
                .map(match -> match.group()).filter(html -> html.contains(title)).findFirst().orElseThrow();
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
