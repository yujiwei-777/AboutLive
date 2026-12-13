package com.aboutlive;

import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api")
class Accounts {
    record Member(long id, String name) {}
    record Credentials(String name, String password) {}

    private final JdbcClient db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    Accounts(JdbcClient db) { this.db = db; }

    static long requireUser(HttpSession session) {
        Member user = (Member) session.getAttribute("member");
        if (user == null) throw new ResponseStatusException(UNAUTHORIZED);
        return user.id();
    }

    @GetMapping("/me")
    Member current(HttpSession session) {
        return (Member) session.getAttribute("member");
    }

    @PostMapping("/register")
    Member register(@RequestBody Credentials input, HttpSession session) {
        String name = checkedName(input);
        try {
            db.sql("INSERT INTO members(nickname,password_hash) VALUES (?,?)")
                .params(name, encoder.encode(input.password())).update();
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT);
        }
        return login(input, session);
    }

    private String checkedName(Credentials input) {
        if (input.name() == null || !input.name().strip().matches("[\\p{L}0-9_]{2,20}")
                || input.password() == null || input.password().isBlank() || input.password().length() < 8
                || input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        return input.name().strip();
    }

    @PostMapping("/login")
    Member login(@RequestBody Credentials input, HttpSession session) {
        String name = checkedName(input);
        var member = db.sql("SELECT id,nickname,password_hash FROM members WHERE nickname=? AND password_hash IS NOT NULL")
            .param(name).query((rs, i) -> {
                if (!encoder.matches(input.password(), rs.getString(3))) throw new ResponseStatusException(UNAUTHORIZED);
                return new Member(rs.getLong(1), rs.getString(2));
            }).optional().orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
        session.setAttribute("member", member);
        return member;
    }

    @PostMapping("/logout")
    void logout(HttpSession session) { session.invalidate(); }
}
