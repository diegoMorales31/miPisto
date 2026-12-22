package com.mipisto.repository;

import org.springframework.security.web.authentication.rememberme.JdbcTokenRepositoryImpl;

import javax.sql.DataSource;

/** "Keep me signed in" tokens, in the persistent_logins table (Flyway V5). */
public class RememberMeTokenRepository extends JdbcTokenRepositoryImpl {

    public RememberMeTokenRepository(DataSource dataSource) {
        setDataSource(dataSource);
    }

    /** Forgets every remembered browser of the user except one; {@code keepSeries} may be null. */
    public void removeOthers(String username, String keepSeries) {
        getJdbcTemplate().update("DELETE FROM persistent_logins WHERE username = ? AND series <> ?",
                username, keepSeries == null ? "" : keepSeries);
    }
}
