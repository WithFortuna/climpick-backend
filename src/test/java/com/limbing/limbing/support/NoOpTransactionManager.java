package com.limbing.limbing.support;

import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

/**
 * 실제 커넥션 없이 트랜잭션 동기화 상태만 만든다. 트랜잭션 경계 테스트에서
 * {@code TransactionSynchronizationManager.isActualTransactionActive()} 로 "지금 트랜잭션 안인가"를 본다.
 */
public class NoOpTransactionManager extends AbstractPlatformTransactionManager {

    @Override
    protected Object doGetTransaction() {
        return new Object();
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
    }

    @Override
    protected void doCommit(DefaultTransactionStatus status) {
    }

    @Override
    protected void doRollback(DefaultTransactionStatus status) {
    }
}
