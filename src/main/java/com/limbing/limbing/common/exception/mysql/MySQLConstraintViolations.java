package com.limbing.limbing.common.exception.mysql;

import java.sql.SQLIntegrityConstraintViolationException;

public class MySQLConstraintViolations {
	public static final int MYSQL_DUPLICATE_ERROR_CODE = 1062;
	public static final String MYSQL_DUPLICATE_STATE = "23000";

	public static boolean isDuplicateErrorFor(Throwable cause, String uniqueKeyName) {
		if (!(cause instanceof SQLIntegrityConstraintViolationException sqlEx)) {
			return false;
		}

		return isDuplicateException(sqlEx) && isTargetKey(sqlEx.getMessage(), uniqueKeyName);
	}

	private static boolean isTargetKey(String exceptionMessage, String uniqueKeyName) {
		return exceptionMessage != null && exceptionMessage.contains(uniqueKeyName);
	}

	private static boolean isDuplicateException(SQLIntegrityConstraintViolationException sqlEx) {
		return MYSQL_DUPLICATE_STATE.equals(sqlEx.getSQLState())
			&& MYSQL_DUPLICATE_ERROR_CODE == sqlEx.getErrorCode();
	}
}
