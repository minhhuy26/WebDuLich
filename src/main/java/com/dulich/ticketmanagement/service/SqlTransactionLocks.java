package com.dulich.ticketmanagement.service;

import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.springframework.stereotype.Component;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.sql.Types;

/** Cross-request locks live in SQL Server and are released with the owning transaction. */
@Component
public class SqlTransactionLocks {
    private final EntityManager em;
    public SqlTransactionLocks(EntityManager em) { this.em=em; }
    public void acquire(String resource) {
        int result=em.unwrap(Session.class).doReturningWork(connection -> {
            if(connection.getAutoCommit()) throw new IllegalStateException("SQL application locks require the service transaction");
            // SQL Server may not have materialized a JDBC transaction before its first statement.
            // sp_getapplock with Transaction ownership requires an active server transaction.
            try(var begin=connection.createStatement()) {
                begin.execute("IF @@TRANCOUNT=0 BEGIN TRANSACTION");
            }
            try(var call=connection.prepareCall("{? = call sys.sp_getapplock(?, ?, ?, ?)}")) {
                call.registerOutParameter(1,Types.INTEGER);
                call.setString(2,resource);call.setString(3,"Exclusive");
                call.setString(4,"Transaction");call.setInt(5,5000);
                call.execute();return call.getInt(1);
            }
        });
        if(result<0) throw new BusinessException("Dữ liệu đang được cập nhật. Vui lòng thử lại.");
    }
}
