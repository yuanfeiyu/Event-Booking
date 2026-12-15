package com.campus.activities.settings;

import java.net.URI;
import java.sql.Types;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PublicAddressRepository {

    private final JdbcClient database;

    PublicAddressRepository(JdbcClient database) {
        this.database = database;
    }

    boolean initialized() {
        return database.sql("SELECT EXISTS (SELECT 1 FROM public_address_settings WHERE id = 1)")
                .query(Boolean.class).single();
    }

    void initialize(URI fixedOrigin) {
        database.sql("""
                INSERT INTO public_address_settings (id, fixed_origin) VALUES (1, :origin)
                ON DUPLICATE KEY UPDATE id = 1
                """)
                .param("origin", fixedOrigin == null ? null : fixedOrigin.toString(), Types.VARCHAR)
                .update();
    }

    URI fixedOrigin() {
        return database.sql("SELECT fixed_origin FROM public_address_settings WHERE id = 1")
                .query(String.class).optional().map(URI::create).orElse(null);
    }

    void save(URI fixedOrigin) {
        database.sql("UPDATE public_address_settings SET fixed_origin = :origin WHERE id = 1")
                .param("origin", fixedOrigin == null ? null : fixedOrigin.toString(), Types.VARCHAR)
                .update();
    }
}
