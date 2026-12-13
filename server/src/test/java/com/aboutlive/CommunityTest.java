package com.aboutlive;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:community;MODE=MySQL;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
@Transactional
class CommunityTest {
    @Autowired MockMvc mvc;
    @Autowired org.springframework.jdbc.core.simple.JdbcClient db;

    @Test void privateMessages() throws Exception {
        var sender = register("sender");
        var reader = register("reader");
        var other = register("other");
        long to = Accounts.requireUser(reader), from = Accounts.requireUser(sender);
        mvc.perform(post("/api/messages/" + to).session(sender).contentType("application/json")
            .content("{\"content\":\"hello\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/messages").session(reader)).andExpect(jsonPath("$[0].unread").value(1));
        mvc.perform(get("/api/messages/" + from).session(other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/messages/" + from).session(reader)).andExpect(jsonPath("$[0].content").value("hello"));
        mvc.perform(put("/api/messages/" + from + "/read/999").session(reader)).andExpect(status().isOk());
        mvc.perform(get("/api/messages").session(reader)).andExpect(jsonPath("$[0].unread").value(0));
    }

    @Test void moderation() throws Exception {
        var user = register("reviewer");
        mvc.perform(get("/api/admin").session(user)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/posts/3?hide=true").session(user)).andExpect(status().isForbidden());
        db.sql("INSERT INTO community_admins VALUES (?)").param(Accounts.requireUser(user)).update();
        mvc.perform(get("/api/admin").session(user)).andExpect(jsonPath("$.posts.length()").value(3));
        mvc.perform(put("/api/admin/posts/3?hide=true").session(user)).andExpect(status().isOk());
        mvc.perform(get("/api/posts")).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(put("/api/admin/posts/3?hide=false").session(user)).andExpect(status().isOk());
        mvc.perform(get("/api/posts")).andExpect(jsonPath("$.length()").value(3));
    }

    MockHttpSession register(String name) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/register").session(session).contentType("application/json")
                .content("{\"name\":\"" + name + "\",\"password\":\"example-only\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(name))
            .andExpect(jsonPath("$.password").doesNotExist());
        return session;
    }

    @Test void publicationAndOwnership() throws Exception {
        var owner = register("author");
        var other = register("reader");
        mvc.perform(post("/api/posts").session(owner).contentType("application/json")
            .content("{\"content\":\"sample\",\"topic\":\"life\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/posts?q=sample&scope=mine").session(owner)).andExpect(jsonPath("$[0].mine").value(true));
        mvc.perform(delete("/api/posts/3").session(other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/posts?before=3")).andExpect(jsonPath("$[0].id").value(2));
    }

    @Test void savesAndComments() throws Exception {
        var user = register("student");
        for (int i=0; i<2; i++) mvc.perform(put("/api/posts/3/favorite").session(user)).andExpect(status().isOk());
        mvc.perform(get("/api/posts?scope=saved").session(user)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(delete("/api/posts/3/favorite").session(user)).andExpect(status().isOk());
        mvc.perform(get("/api/posts?scope=saved").session(user)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(post("/api/posts/3/comments").session(user).contentType("application/json")
            .content("{\"content\":\"hello\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/posts/3/comments")).andExpect(jsonPath("$[0].author").value("student"));
    }

    @Test void validationAndLogout() throws Exception {
        var user = register("student");
        mvc.perform(post("/api/posts").session(user).contentType("application/json")
            .content("{\"content\":\" \",\"topic\":\"life\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/logout").session(user)).andExpect(status().isOk());
        mvc.perform(put("/api/posts/3/favorite")).andExpect(status().isUnauthorized());
    }
}
