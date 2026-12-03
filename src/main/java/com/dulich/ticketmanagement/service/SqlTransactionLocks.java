package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.exception.BusinessException;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;

/** Locks shared between web instances, released with the owning transaction. */
@Component
public class SqlTransactionLocks {
    private static final String RETRY_MESSAGE = "Dữ liệu đang được cập nhật. Vui lòng thử lại.";
    private final EntityManager em;

    public SqlTransactionLocks(EntityManager em) {
        this.em = em;
    }

    public void acquire(String resource) {
        int result = em.unwrap(Session.class).doReturningWork(connection -> {
            if (connection.getAutoCommit()) {
                throw new IllegalStateException("SQL application locks require the service transaction");
            }
            if ("PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                return acquirePostgres(connection, resource);
            }
            return acquireSqlServer(connection, resource);
        });
        if (result < 0) {
            throw new BusinessException(RETRY_MESSAGE);
        }
    }

    private int acquirePostgres(Connection connection, String resource) throws SQLException {
        try (var query = connection.prepareStatement(
                "SELECT pg_advisory_xact_lock(hashtextextended('tobigo:' || ?, 0))")) {
            query.setString(1, resource);
            query.setQueryTimeout(5);
            query.execute();
            return 0;
        } catch (SQLException failure) {
            if ("57014".equals(failure.getSQLState())) {
                return -1;
            }
            throw failure;
        }
    }

    private int acquireSqlServer(Connection connection, String resource) throws SQLException {
        // JDBC may not have materialized a server transaction before its first statement.
        try (var begin = connection.createStatement()) {
            begin.execute("IF @@TRANCOUNT=0 BEGIN TRANSACTION");
        }
        try (var call = connection.prepareCall("{? = call sys.sp_getapplock(?, ?, ?, ?)}")) {
            call.registerOutParameter(1, Types.INTEGER);
            call.setString(2, resource);
            call.setString(3, "Exclusive");
            call.setString(4, "Transaction");
            call.setInt(5, 5000);
            call.execute();
            return call.getInt(1);
        }
    }
}
