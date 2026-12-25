package com.mipisto;

import com.mipisto.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** The first account can only be created by whoever can read the server's log. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:setupcode;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
class SetupCodeTest {

    private static final String PASSWORD = "a long test password";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private AppUserRepository users;

    @Test
    void theCodeFromTheLogIsNeeded(CapturedOutput log) throws Exception {
        mvc.perform(get("/setup")).andExpect(content().string(containsString("Setup code")));
        for (String wrong : new String[] {null, "", "AAAA-AAAA"}) {
            var request = post("/setup").with(csrf()).param("username", "intruder")
                    .param("password", PASSWORD).param("confirmPassword", PASSWORD);
            if (wrong != null) {
                request.param("code", wrong);
            }
            mvc.perform(request).andExpect(content().string(containsString("setup code is not correct")));
        }
        assertThat(users.count()).isZero();

        Matcher code = Pattern.compile("setup code: (\\S+)").matcher(log.getAll());
        assertThat(code.find()).isTrue();
        mvc.perform(post("/setup").with(csrf()).param("username", "owner").param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD).param("code", " " + code.group(1).toLowerCase() + " "))
                .andExpect(redirectedUrl("/login"));
        assertThat(users.count()).isEqualTo(1);
    }
}
