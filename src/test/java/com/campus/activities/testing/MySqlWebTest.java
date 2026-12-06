package com.campus.activities.testing;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
    "spring.datasource.url=${ACTIVITY_TEST_DB_URL}",
    "spring.datasource.username=${ACTIVITY_TEST_DB_USER}",
    "spring.datasource.password=${ACTIVITY_TEST_DB_PASSWORD:${activity.test-db.password:}}",
    "app.admin.username=admin",
    "app.admin.password=LocalTest01!-Admin",
    "app.public-base-url=http://campus.test:8080"
})
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ACTIVITY_TEST_DB_URL", matches = ".+")
public @interface MySqlWebTest {}
