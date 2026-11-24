package com.sistemaposjcs.sistemaposjcs.modules.autorizacion.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AccionRequerida {
    String value();
}
