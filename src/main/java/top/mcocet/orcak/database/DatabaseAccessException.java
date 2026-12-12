package top.mcocet.orcak.database;

/**
 * 表示数据库访问失败，调用方不得将其当作“数据不存在”处理。
 */
public class DatabaseAccessException extends RuntimeException {

    public DatabaseAccessException(String message) {
        super(message);
    }

    public DatabaseAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
