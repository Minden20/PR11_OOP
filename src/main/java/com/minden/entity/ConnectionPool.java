package com.minden.entity;

import com.minden.config.DatabaseConfig;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import javax.sql.DataSource;

public class ConnectionPool {

    private final BlockingQueue<Connection> pool;
    private final DataSource dataSource;

    public ConnectionPool(int poolSize) throws SQLException {
        this.dataSource = DatabaseConfig.initialize(); 
        this.pool = new ArrayBlockingQueue<>(poolSize);

        for (int i = 0; i < poolSize; i++) {
            pool.add(dataSource.getConnection());
        }
    }

    public Connection getConnection() throws InterruptedException {
        Connection realConnection = pool.take();
        
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class[]{Connection.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("close")) {
                        releaseConnection(realConnection);
                        return null;
                    }
                    return method.invoke(realConnection, args);
                }
        );
    }

    public void releaseConnection(Connection connection) {
        if (connection != null) {
            pool.offer(connection);
        }
    }

    public void shutdown() {
        for (Connection conn : pool) {
            try {
                conn.setAutoCommit(true);
                conn.close();
            } catch (SQLException e) {
                // ignore
            }
        }
    }
}
