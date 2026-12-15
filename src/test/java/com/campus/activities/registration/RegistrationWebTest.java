package com.campus.activities.registration;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class RegistrationWebTest extends ActivityWebTestSupport {

    @Test
    void publicRegistrationIsSavedAndVisibleOnlyInTheAdministratorList() throws Exception {
        String title = "扫码报名活动-" + UUID.randomUUID();
        String registrationPath = publishAndOpenRegistration(title, 2);
        web.perform(get(registrationPath))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("姓名")))
                .andExpect(content().string(containsString("手机号")))
                .andExpect(content().string(containsString("计算机学院")));

        web.perform(submitRegistration(registrationPath, "示例参与人", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")))
                .andExpect(content().string(containsString("138****1234")))
                .andExpect(content().string(containsString("返回活动海报")))
                .andExpect(content().string(not(containsString("提交报名"))))
                .andExpect(content().string(not(containsString("13800001234"))));

        web.perform(get(registrationPath))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("示例参与人"))));
        String row = activityRow(adminListPage(title), title);
        assertThat(row).contains("1 / 2");
        String detailsPath = linkTarget(row, "href", "/admin/activities/");
        web.perform(get(detailsPath))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(get(detailsPath).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("示例参与人")))
                .andExpect(content().string(containsString("138****1234")))
                .andExpect(content().string(containsString("计算机学院")));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            '', 13800001234, 1, 请填写姓名
            示例参与人, '', 1, 请填写手机号
            示例参与人, 12345678901, 1, 请输入有效的中国大陆手机号
            示例参与人, 13800001234, '', 请选择学院
            示例参与人, 13800001234, 9999, 请选择有效的学院
            示例参与人, 13800001234, other, 请选择有效的学院
            """)
    void invalidRegistrationShowsAFieldMessageAndDoesNotTakeAPlace(
            String name, String mobile, String college, String message) throws Exception {
        String title = "校验报名字段-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);

        web.perform(submitRegistration(path, name, mobile, college))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(message)));
        assertThat(activityRow(adminListPage(title), title)).contains("0 / 2");
    }

    @Test
    void sameMobileCanRegisterOncePerActivityIncludingWhenTheFirstActivityIsFull() throws Exception {
        String firstTitle = "第一场活动-" + UUID.randomUUID();
        String first = publishAndOpenRegistration(firstTitle, 1);

        web.perform(submitRegistration(first, "报名测试", " 13800001234 ", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")));
        web.perform(submitRegistration(first, "再次提交", "13800001234", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已报名")));
        assertThat(activityRow(adminListPage(firstTitle), firstTitle)).contains("1 / 1");

        String secondTitle = "第二场活动-" + UUID.randomUUID();
        String second = publishAndOpenRegistration(secondTitle, 2);
        web.perform(submitRegistration(second, "报名测试", "13800001234", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名成功")));
        assertThat(activityRow(adminListPage(secondTitle), secondTitle)).contains("1 / 2");
    }

    @Test
    void savedRegistrationLinkCannotAcceptSubmissionAtTheDeadline() throws Exception {
        String title = "截止边界活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        at("2026-12-10T04:15:00Z");

        web.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("提交报名"))));
        web.perform(submitRegistration(path, "截止后报名", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("报名成功"))));
        assertThat(activityRow(adminListPage(title), title)).contains("0 / 2");
    }

    @Test
    void repeatSubmissionAtTheDeadlineAcknowledgesTheExistingRegistration() throws Exception {
        String title = "已报名的截止边界活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(path, "已报名参与人", "13800001234", "1"))
                .andExpect(content().string(containsString("报名成功")));

        at("2026-12-10T04:15:00Z");
        web.perform(submitRegistration(path, "已报名参与人", "13800001234", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("该手机号已报名")))
                .andExpect(content().string(containsString("报名已截止")))
                .andExpect(content().string(not(containsString("提交报名"))));
        assertThat(activityRow(adminListPage(title), title)).contains("1 / 2");
    }

    @Test
    void concurrentSubmissionsContendForExactlyOneRemainingPlace() throws Exception {
        String title = "名额竞争活动-" + UUID.randomUUID();
        String path = publishAndOpenRegistration(title, 2);
        web.perform(submitRegistration(path, "已有报名", "13800001234", "1"))
                .andExpect(content().string(containsString("报名成功")));

        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try (var submissions = Executors.newFixedThreadPool(2)) {
            var first = submissions.submit(() -> concurrentSubmission(path, "13800001235", ready, start));
            var second = submissions.submit(() -> concurrentSubmission(path, "13800001236", ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(results.stream().filter(result -> result.contains("报名成功"))).hasSize(1);
            assertThat(results.stream().filter(result -> result.contains("已满员"))).hasSize(1);
        }
        assertThat(activityRow(adminListPage(title), title)).contains("2 / 2");
        web.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("已满员")))
                .andExpect(content().string(not(containsString("提交报名"))));
    }

    private String concurrentSubmission(String path, String mobile, CountDownLatch ready, CountDownLatch start)
            throws Exception {
        ready.countDown();
        assertThat(start.await(10, TimeUnit.SECONDS)).isTrue();
        return web.perform(submitRegistration(path, "争抢名额", mobile, "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
}
