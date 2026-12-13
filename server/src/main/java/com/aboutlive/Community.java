package com.aboutlive;

import jakarta.servlet.http.HttpSession;
import java.util.Base64;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static com.aboutlive.Accounts.requireUser;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/posts")
class Community {
    record Post(long id, String author, String content, String topic, String cover,
                boolean mine, boolean saved, int count) {}
    record Draft(String content, String topic, String cover) {}
    record Reply(String author, String content) {}

    private final JdbcClient db;

    Community(JdbcClient db) { this.db = db; }

    @GetMapping
    List<Post> feed(@RequestParam(defaultValue = "") String q,
                    @RequestParam(defaultValue = "all") String scope,
                    @RequestParam(defaultValue = "9223372036854775807") long before,
                    HttpSession session) {
        var user = (Accounts.Member) session.getAttribute("member");
        long viewer = user == null ? 0 : user.id();
        if (!scope.equals("all")) requireUser(session);
        return db.sql("""
                SELECT p.id, m.nickname, p.content, p.topic, p.cover, p.member_id = ? AS mine,
                       f.post_id IS NOT NULL AS saved,
                       (SELECT COUNT(*) FROM comments c WHERE c.post_id=p.id) AS replies
                FROM posts p JOIN members m ON p.member_id=m.id
                LEFT JOIN favorites f ON f.post_id=p.id AND f.member_id=?
                WHERE NOT EXISTS (SELECT 1 FROM hidden_posts h WHERE h.post_id=p.id)
                AND p.id < ? AND (?='all' OR (?='mine' AND p.member_id=?)
                       OR (?='saved' AND f.post_id IS NOT NULL))
                AND LOCATE(LOWER(?),LOWER(CONCAT(p.content,' ',p.topic,' ',m.nickname))) > 0
                ORDER BY p.id DESC LIMIT 12
                """).params(viewer, viewer, before, scope, scope, viewer, scope, q.strip())
            .query((rs, i) -> new Post(rs.getLong(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getBoolean(6), rs.getBoolean(7), rs.getInt(8))).list();
    }

    private String text(String value, int max) {
        if (value == null || value.isBlank() || value.length() > max) throw new ResponseStatusException(BAD_REQUEST);
        return value.strip();
    }

    @PostMapping
    void publish(@RequestBody Draft draft, HttpSession session) {
        long user = requireUser(session);
        String cover = draft.cover();
        if (cover != null && !cover.isEmpty()) {
            if (!cover.startsWith("data:image/jpeg;base64,") || cover.length() > 700000)
                throw new ResponseStatusException(BAD_REQUEST);
            try {
                byte[] bytes = Base64.getDecoder().decode(cover.substring(23));
                if (bytes.length < 4 || bytes[0] != -1 || bytes[1] != -40) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new ResponseStatusException(BAD_REQUEST);
            }
        }
        db.sql("INSERT INTO posts(member_id,content,topic,cover) VALUES (?,?,?,?)")
            .params(user, text(draft.content(), 500), text(draft.topic(), 20), cover == null ? "" : cover).update();
    }

    @DeleteMapping("/{id}")
    void delete(@PathVariable long id, HttpSession session) {
        if (db.sql("DELETE FROM posts WHERE id=? AND member_id=?").params(id, requireUser(session)).update() == 0)
            throw new ResponseStatusException(NOT_FOUND);
    }

    @PutMapping("/{id}/favorite")
    void save(@PathVariable long id, HttpSession session) {
        try {
            db.sql("INSERT INTO favorites(member_id,post_id) VALUES (?,?)").params(requireUser(session), id).update();
        } catch (DuplicateKeyException alreadySaved) {
            // A repeated PUT leaves the same membership intact.
        }
    }

    @DeleteMapping("/{id}/favorite")
    void unsave(@PathVariable long id, HttpSession session) {
        db.sql("DELETE FROM favorites WHERE member_id=? AND post_id=?").params(requireUser(session), id).update();
    }

    @GetMapping("/{id}/comments")
    List<Reply> comments(@PathVariable long id) {
        return db.sql("""
            SELECT m.nickname,c.content FROM comments c JOIN members m ON c.member_id=m.id
            WHERE c.post_id=? AND NOT EXISTS (SELECT 1 FROM hidden_posts h WHERE h.post_id=c.post_id) ORDER BY c.id
            """).param(id).query((rs, i) -> new Reply(rs.getString(1), rs.getString(2))).list();
    }

    @PostMapping("/{id}/comments")
    void comment(@PathVariable long id, @RequestBody Reply reply, HttpSession session) {
        if (db.sql("INSERT INTO comments(member_id,post_id,content) SELECT ?,?,? WHERE NOT EXISTS (SELECT 1 FROM hidden_posts WHERE post_id=?)")
            .params(requireUser(session), id, text(reply.content(), 200), id).update() == 0)
            throw new ResponseStatusException(NOT_FOUND);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    @ResponseStatus(NOT_FOUND)
    void missingPost() {}
}
