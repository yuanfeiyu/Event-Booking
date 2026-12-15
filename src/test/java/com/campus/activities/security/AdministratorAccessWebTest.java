package com.campus.activities.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import com.campus.activities.testing.ActivityWebTestSupport;
import com.campus.activities.testing.MySqlWebTest;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@MySqlWebTest
class AdministratorAccessWebTest extends ActivityWebTestSupport {

    @Test
    void administratorCanSignInOpenTheDashboardAndSignOut() throws Exception {
        var login = web.perform(formLogin("/login").user("admin").password("LocalTest01!-Admin"))
                .andExpect(authenticated().withUsername("admin"))
                .andExpect(redirectedUrl("/admin/dashboard"))
                .andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        web.perform(get("/admin/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("工作台")))
                .andExpect(content().string(containsString("系统设置")));
        web.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
        web.perform(get("/admin/dashboard")).andExpect(status().is3xxRedirection());
    }

    @Test
    void unauthenticatedOrForgedRequestsCannotCreateAnActivity() throws Exception {
        web.perform(get("/admin/activities"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(post("/admin/activities").with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
        web.perform(post("/admin/activities").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}
