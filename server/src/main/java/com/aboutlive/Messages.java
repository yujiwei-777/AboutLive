package com.aboutlive;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import static com.aboutlive.Accounts.requireUser;

@RestController
@RequestMapping("/api/messages")
class Messages {
    record Contact(long id, String name, int unread) {}
    record Message(long id, boolean mine, String content, LocalDateTime sentAt) {}
    record Text(String content) {}
    private final JdbcClient db;

    Messages(JdbcClient db) { this.db = db; }

    @GetMapping
    List<Contact> contacts(HttpSession session) {
        long me = requireUser(session);
        return db.sql("""
            SELECT m.id,m.nickname,(SELECT COUNT(*) FROM messages d
                WHERE d.recipient=? AND d.sender=m.id AND d.seen=FALSE) AS unread
            FROM members m WHERE m.id<>? AND m.password_hash IS NOT NULL ORDER BY unread DESC,m.id
            """).params(me, me).query((r,i) -> new Contact(r.getLong(1),r.getString(2),r.getInt(3))).list();
    }

    @GetMapping("/{peer}")
    List<Message> history(@PathVariable long peer, @RequestParam(defaultValue="0") long after, HttpSession session) {
        long me = requireUser(session);
        return db.sql("""
            SELECT id,sender=?,content,sent_at FROM messages WHERE id>? AND
            ((sender=? AND recipient=?) OR (sender=? AND recipient=?)) ORDER BY id LIMIT 100
            """).params(me,after,me,peer,peer,me).query((r,i) -> new Message(r.getLong(1),r.getBoolean(2),
                r.getString(3),r.getTimestamp(4).toLocalDateTime())).list();
    }

    @PutMapping("/{peer}/read/{last}")
    void read(@PathVariable long peer, @PathVariable long last, HttpSession session) {
        db.sql("UPDATE messages SET seen=TRUE WHERE recipient=? AND sender=? AND id<=? AND seen=FALSE")
            .params(requireUser(session),peer,last).update();
    }

    @PostMapping("/{peer}")
    void send(@PathVariable long peer, @RequestBody Text text, HttpSession session) {
        long me = requireUser(session);
        if (me == peer || text.content() == null || text.content().isBlank() || text.content().length()>500)
            throw new ResponseStatusException(BAD_REQUEST);
        if (db.sql("INSERT INTO messages(sender,recipient,content) SELECT ?,id,? FROM members WHERE id=? AND password_hash IS NOT NULL")
            .params(me,text.content().strip(),peer).update()==0) throw new ResponseStatusException(NOT_FOUND);
    }
}
