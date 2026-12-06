package com.limbing.limbing.common.config;

import org.hibernate.boot.model.FunctionContributions;
import org.hibernate.boot.model.FunctionContributor;
import org.hibernate.type.BasicType;
import org.hibernate.type.StandardBasicTypes;

/**
 * [INTERNAL] MySQL spatial 함수를 HQL 에 Boolean 반환으로 등록한다.
 * 미등록 함수는 Hibernate 가 반환 타입을 Object 로 보고 {@code = true} 비교를 거부하므로,
 * QueryDSL 템플릿에서 술어로 쓰려면 여기서 타입을 알려줘야 한다.
 * ServiceLoader(META-INF/services/org.hibernate.boot.model.FunctionContributor)로 로드된다.
 */
public class MySqlSpatialFunctionContributor implements FunctionContributor {

    @Override
    public void contributeFunctions(FunctionContributions functionContributions) {
        BasicType<Boolean> booleanType = functionContributions.getTypeConfiguration()
                .getBasicTypeRegistry()
                .resolve(StandardBasicTypes.BOOLEAN);
        functionContributions.getFunctionRegistry()
                .registerPattern("MBRContains", "MBRContains(?1, ?2)", booleanType);
    }
}
