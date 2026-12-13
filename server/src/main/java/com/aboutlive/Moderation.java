package com.aboutlive;

import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/admin")
class Moderation {
    record Item(long id, String author, String content, boolean hidden) {}
    record Report(int members, List<Item> posts, List<Item> comments) {}
    private final JdbcClient db;

    Moderation(JdbcClient db) { this.db = db; }

    @GetMapping("/access")
    boolean access(HttpSession session) {
        return db.sql("SELECT COUNT(*) FROM community_admins WHERE member_id=?")
            .param(Accounts.requireUser(session)).query(Integer.class).single() > 0;
    }

    private void check(HttpSession session) {
        if (!access(session)) throw new ResponseStatusException(FORBIDDEN);
    }

    @GetMapping
    Report report(HttpSession session) {
        check(session);
        return new Report(db.sql("SELECT COUNT(*) FROM members WHERE password_hash IS NOT NULL").query(Integer.class).single(),
            db.sql("""
                SELECT p.id,m.nickname,p.content,h.post_id IS NOT NULL FROM posts p
                JOIN members m ON m.id=p.member_id LEFT JOIN hidden_posts h ON h.post_id=p.id ORDER BY p.id DESC
                """).query((r,i) -> new Item(r.getLong(1),r.getString(2),r.getString(3),r.getBoolean(4))).list(),
            db.sql("SELECT c.id,m.nickname,c.content FROM comments c JOIN members m ON m.id=c.member_id ORDER BY c.id DESC")
                .query((r,i) -> new Item(r.getLong(1),r.getString(2),r.getString(3),false)).list());
    }

    @PutMapping("/posts/{id}")
    void visibility(@PathVariable long id, @RequestParam boolean hide, HttpSession session) {
        check(session);
        if (!hide) {
            db.sql("DELETE FROM hidden_posts WHERE post_id=?").param(id).update();
            return;
        }
        try {
            if (db.sql("INSERT INTO hidden_posts(post_id) SELECT id FROM posts WHERE id=?").param(id).update()==0)
                throw new ResponseStatusException(NOT_FOUND);
        } catch (DuplicateKeyException alreadyHidden) { /* idempotent PUT */ }
    }

    @DeleteMapping("/comments/{id}")
    void delete(@PathVariable long id, HttpSession session) {
        check(session);
        db.sql("DELETE FROM comments WHERE id=?").param(id).update();
    }
}
