package com.voiceconnect.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.SQLException
import java.sql.Types

/** Thin JDBC layer: one transaction per request step, plain SQL that runs on Postgres and on H2 (tests, local). */
class Db(config: Config) {
    val ds = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.databaseUrl.ifBlank { "jdbc:h2:mem:vc${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1" }
            config.databaseUser?.let { username = it }
            config.databasePassword?.let { password = it }
            maximumPoolSize = 8
            isAutoCommit = false
            transactionIsolation = "TRANSACTION_READ_COMMITTED"
        },
    )

    fun <T> tx(block: Tx.() -> T): T = ds.connection.use { c ->
        try {
            val r = Tx(c).block()
            c.commit()
            r
        } catch (e: Throwable) {
            c.rollback()
            throw e
        }
    }

    fun migrate() = tx { SCHEMA.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { exec(it) } }

    companion object {
        val SCHEMA = """
            CREATE TABLE IF NOT EXISTS users (
              id VARCHAR(40) PRIMARY KEY,
              mobile VARCHAR(15) UNIQUE,
              email VARCHAR(200),
              email_verified BOOLEAN NOT NULL DEFAULT FALSE,
              full_name VARCHAR(80) NOT NULL DEFAULT '',
              display_name VARCHAR(40) NOT NULL DEFAULT '',
              dob VARCHAR(10) NOT NULL DEFAULT '',
              city VARCHAR(60) NOT NULL DEFAULT '',
              state VARCHAR(60) NOT NULL DEFAULT '',
              languages VARCHAR(200) NOT NULL DEFAULT '',
              bio VARCHAR(400) NOT NULL DEFAULT '',
              interests VARCHAR(300) NOT NULL DEFAULT '',
              avatar_id VARCHAR(40),
              selfie_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
              id_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
              status VARCHAR(20) NOT NULL DEFAULT 'ONBOARDING',
              hidden BOOLEAN NOT NULL DEFAULT FALSE,
              rate_per_minute INT NOT NULL DEFAULT 2,
              who_can_call VARCHAR(20) NOT NULL DEFAULT 'VERIFIED_USERS',
              show_online BOOLEAN NOT NULL DEFAULT TRUE,
              allow_notifications BOOLEAN NOT NULL DEFAULT TRUE,
              available_for_calls BOOLEAN NOT NULL DEFAULT TRUE,
              last_seen_ms BIGINT NOT NULL DEFAULT 0,
              created_ms BIGINT NOT NULL,
              legal_version VARCHAR(20),
              consent_ms BIGINT,
              deletion_due_ms BIGINT,
              push_token VARCHAR(400),
              gender VARCHAR(10)
            );
            ALTER TABLE users ADD COLUMN IF NOT EXISTS gender VARCHAR(10);
            ALTER TABLE users ADD COLUMN IF NOT EXISTS role VARCHAR(10);
            UPDATE users SET role = CASE WHEN gender = 'FEMALE' THEN 'LISTENER' ELSE 'CALLER' END WHERE role IS NULL AND gender IS NOT NULL;
            ALTER TABLE users ADD COLUMN IF NOT EXISTS payout_name VARCHAR(80);
            ALTER TABLE users ADD COLUMN IF NOT EXISTS payout_upi VARCHAR(260);
            ALTER TABLE users ADD COLUMN IF NOT EXISTS payout_pan VARCHAR(10);
            CREATE TABLE IF NOT EXISTS sessions (
              token_hash VARCHAR(64) PRIMARY KEY,
              user_id VARCHAR(40) NOT NULL,
              created_ms BIGINT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS sessions_user ON sessions(user_id);
            CREATE TABLE IF NOT EXISTS otps (
              request_id VARCHAR(40) PRIMARY KEY,
              kind VARCHAR(10) NOT NULL,
              target VARCHAR(200) NOT NULL,
              user_id VARCHAR(40),
              code_hash VARCHAR(64) NOT NULL,
              expires_ms BIGINT NOT NULL,
              attempts INT NOT NULL DEFAULT 0,
              used BOOLEAN NOT NULL DEFAULT FALSE,
              created_ms BIGINT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS media (
              id VARCHAR(40) PRIMARY KEY,
              owner_id VARCHAR(40) NOT NULL,
              kind VARCHAR(10) NOT NULL,
              content_type VARCHAR(40) NOT NULL,
              bytes BYTEA NOT NULL,
              created_ms BIGINT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS favourites (
              user_id VARCHAR(40) NOT NULL,
              peer_id VARCHAR(40) NOT NULL,
              PRIMARY KEY (user_id, peer_id)
            );
            ALTER TABLE favourites ADD COLUMN IF NOT EXISTS alerted_ms BIGINT NOT NULL DEFAULT 0;
            CREATE TABLE IF NOT EXISTS blocks (
              user_id VARCHAR(40) NOT NULL,
              peer_id VARCHAR(40) NOT NULL,
              created_ms BIGINT NOT NULL,
              PRIMARY KEY (user_id, peer_id)
            );
            CREATE TABLE IF NOT EXISTS reports (
              id VARCHAR(40) PRIMARY KEY,
              reporter_id VARCHAR(40) NOT NULL,
              reported_id VARCHAR(40) NOT NULL,
              reason VARCHAR(30) NOT NULL,
              note VARCHAR(500) NOT NULL DEFAULT '',
              call_id VARCHAR(40),
              status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
              created_ms BIGINT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS notifications (
              id VARCHAR(40) PRIMARY KEY,
              user_id VARCHAR(40) NOT NULL,
              title VARCHAR(120) NOT NULL,
              body VARCHAR(500) NOT NULL,
              created_ms BIGINT NOT NULL,
              is_read BOOLEAN NOT NULL DEFAULT FALSE
            );
            CREATE INDEX IF NOT EXISTS notifications_user ON notifications(user_id, created_ms);
            CREATE TABLE IF NOT EXISTS ledger (
              id VARCHAR(40) PRIMARY KEY,
              user_id VARCHAR(40) NOT NULL,
              idem_key VARCHAR(300) NOT NULL UNIQUE,
              delta INT NOT NULL,
              type VARCHAR(20) NOT NULL,
              amount_paise BIGINT,
              status VARCHAR(20) NOT NULL,
              reference VARCHAR(300) NOT NULL,
              description VARCHAR(200) NOT NULL,
              created_ms BIGINT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS ledger_user ON ledger(user_id, created_ms);
            CREATE TABLE IF NOT EXISTS calls (
              id VARCHAR(40) PRIMARY KEY,
              caller_id VARCHAR(40) NOT NULL,
              callee_id VARCHAR(40) NOT NULL,
              rate INT NOT NULL,
              grace INT NOT NULL,
              status VARCHAR(20) NOT NULL,
              created_ms BIGINT NOT NULL,
              connected_ms BIGINT,
              ended_ms BIGINT,
              caller_seen_ms BIGINT NOT NULL,
              callee_seen_ms BIGINT,
              connected_seconds INT NOT NULL DEFAULT 0,
              charged INT NOT NULL DEFAULT 0,
              end_reason VARCHAR(30)
            );
            CREATE INDEX IF NOT EXISTS calls_caller ON calls(caller_id, created_ms);
            CREATE INDEX IF NOT EXISTS calls_callee ON calls(callee_id, created_ms);
            CREATE TABLE IF NOT EXISTS earnings (
              id VARCHAR(40) PRIMARY KEY,
              user_id VARCHAR(40) NOT NULL,
              idem_key VARCHAR(300) NOT NULL UNIQUE,
              amount_paise BIGINT NOT NULL,
              type VARCHAR(30) NOT NULL,
              reference VARCHAR(300) NOT NULL,
              description VARCHAR(200) NOT NULL,
              created_ms BIGINT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS earnings_user ON earnings(user_id, created_ms);
            CREATE TABLE IF NOT EXISTS payouts (
              id VARCHAR(40) PRIMARY KEY,
              user_id VARCHAR(40) NOT NULL,
              amount_paise BIGINT NOT NULL,
              legal_name VARCHAR(80) NOT NULL,
              upi_id VARCHAR(260) NOT NULL,
              pan VARCHAR(10) NOT NULL,
              status VARCHAR(20) NOT NULL,
              reference VARCHAR(100) NOT NULL DEFAULT '',
              created_ms BIGINT NOT NULL,
              updated_ms BIGINT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS call_feedback (
              call_id VARCHAR(40) PRIMARY KEY,
              caller_id VARCHAR(40) NOT NULL,
              callee_id VARCHAR(40) NOT NULL,
              rating INT,
              problem VARCHAR(30),
              note VARCHAR(500) NOT NULL DEFAULT '',
              status VARCHAR(20) NOT NULL DEFAULT 'NONE',
              created_ms BIGINT NOT NULL
            );
            CREATE INDEX IF NOT EXISTS call_feedback_callee ON call_feedback(callee_id);
            CREATE TABLE IF NOT EXISTS kv (
              k VARCHAR(60) PRIMARY KEY,
              v VARCHAR(200) NOT NULL
            );
            CREATE TABLE IF NOT EXISTS audit (
              id VARCHAR(40) PRIMARY KEY,
              action VARCHAR(40) NOT NULL,
              target VARCHAR(40),
              detail VARCHAR(500),
              created_ms BIGINT NOT NULL
            )
        """.trimIndent()
    }
}

class Tx(val c: Connection) {
    private fun prepare(sql: String, args: Array<out Any?>): PreparedStatement = c.prepareStatement(sql).apply {
        args.forEachIndexed { i, a ->
            when (a) {
                null -> setNull(i + 1, Types.NULL)
                is String -> setString(i + 1, a)
                is Int -> setInt(i + 1, a)
                is Long -> setLong(i + 1, a)
                is Boolean -> setBoolean(i + 1, a)
                is ByteArray -> setBytes(i + 1, a)
                else -> setObject(i + 1, a)
            }
        }
    }

    fun exec(sql: String, vararg args: Any?): Int = prepare(sql, args).use { it.executeUpdate() }

    /** Insert that is ignored when a unique key already exists. Returns false if it was a duplicate. */
    fun insertIgnore(sql: String, vararg args: Any?): Boolean {
        val sp = c.setSavepoint()
        return try {
            exec(sql, *args)
            c.releaseSavepoint(sp)
            true
        } catch (e: SQLException) {
            if (e.sqlState == "23505" || e.sqlState == "23000") { c.rollback(sp); false } else throw e
        }
    }

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> = prepare(sql, args).use { ps ->
        ps.executeQuery().use { rs -> buildList { while (rs.next()) add(map(rs)) } }
    }

    fun <T> one(sql: String, vararg args: Any?, map: (ResultSet) -> T): T? = query(sql, *args, map = map).firstOrNull()

    fun long(sql: String, vararg args: Any?): Long = one(sql, *args) { it.getLong(1) } ?: 0L
}

fun ResultSet.longOrNull(col: String): Long? = getLong(col).let { if (wasNull()) null else it }
