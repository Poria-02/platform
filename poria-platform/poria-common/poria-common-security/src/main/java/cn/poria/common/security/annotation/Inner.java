/*
 * Copyright (c) 2020 pig4cloud Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.poria.common.security.annotation;

import io.swagger.v3.oas.annotations.Hidden;

import java.lang.annotation.*;

/**
 * 标记无需用户令牌的接口。默认要求内部来源标识，方法配置优先于类配置。
 * 标记的类或方法不展示在 Swagger / OpenAPI 文档中，与 value 的取值无关。
 *
 * @date 2020-06-14
 */
@Target({ ElementType.METHOD, ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Hidden
public @interface Inner {

	/** 为 true 时校验内部来源，为 false 时允许公开访问。 */
	boolean value() default true;

	/**
	 * 需要特殊判空的字段(预留)
	 * @return {}
	 */
	String[] field() default {};

}
