package com.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class BackendApplicationTests {
    @Autowired WebApplicationContext context;

    @Test
    void contextLoads() {
    }

    @Test
    void unauthenticatedApiRequestsReturn401WithAndWithoutWorkspace() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/api/v1/jobs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/jobs").header("X-Workspace-ID", "123")
                .header("Authorization", "Bearer expired-token")).andExpect(status().isUnauthorized());
    }

    @Test
    void corsAllowsLocalhostAndTheNewLanFrontend() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        for (String origin : new String[]{"http://localhost:5174", "http://10.1.3.66:5174"}) {
            mvc.perform(options("/api/v1/workspaces/1/members")
                    .header("Origin", origin).header("Access-Control-Request-Method", "PUT")
                    .header("Access-Control-Request-Headers", "authorization,content-type,x-workspace-id,x-correlation-id"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        mvc.perform(options("/api/v1/workspaces/1/members")
                .header("Origin", "http://untrusted.example.com:5174")
                .header("Access-Control-Request-Method", "PUT")).andExpect(status().isForbidden());
    }

}
