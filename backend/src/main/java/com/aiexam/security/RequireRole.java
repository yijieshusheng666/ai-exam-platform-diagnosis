package com.aiexam.security;

import com.aiexam.common.enums.Role;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口授权声明。未标注的接口默认需要登录。
 * 表 6-2 中的权限列通过本注解落地。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    Role[] value() default {};

    /** 是否允许匿名访问（仅登录接口使用）。 */
    boolean anonymous() default false;
}
