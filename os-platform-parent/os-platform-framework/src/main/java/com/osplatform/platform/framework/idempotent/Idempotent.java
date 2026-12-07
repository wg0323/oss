package com.osplatform.platform.framework.idempotent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 写接口幂等标记，只标注 Controller 映射方法。
 *
 * @author os-platform
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /**
     * 幂等作用域，默认「类名.方法名」。
     */
    String scope() default "";

    /**
     * 应急豁免，常规写接口不得关闭。
     */
    boolean enabled() default true;
}
