package com.zenigraph.common;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

/** アプリで扱う範囲（{@link Months}）の日付であることを確かめる。 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = SupportedDate.Validator.class)
public @interface SupportedDate {

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** {@link SupportedDate} を付けた項目の日付を調べる。 */
    class Validator implements ConstraintValidator<SupportedDate, LocalDate> {

        /** 範囲の中かを調べる。値がないことは必須の確認に任せるため、null は正しいとみなす。 */
        @Override
        public boolean isValid(LocalDate value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            return !value.isBefore(Months.FIRST_DATE) && !value.isAfter(Months.LAST_DATE);
        }
    }
}
