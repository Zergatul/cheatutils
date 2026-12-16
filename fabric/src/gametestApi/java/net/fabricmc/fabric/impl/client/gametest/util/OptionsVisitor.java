/*
 * Copyright (c) 2016, 2017, 2018, 2019 FabricMC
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
package net.fabricmc.fabric.impl.client.gametest.util;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Function;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

/**
 * 1.21.1 backport: replaces the {@code OptionsAccessor} invoker and its {@code Options.FieldAccess} visitors.
 * {@code FieldAccess} is package-private, and Loom applies only the main mod's access widener at compile time.
 * At runtime this module's access widener makes it public, as in Fabric API.
 */
public interface OptionsVisitor {
	int process(String key, int current);

	boolean process(String key, boolean current);

	String process(String key, String current);

	float process(String key, float current);

	<T> T process(String key, T current, Function<String, T> decoder, Function<T, String> encoder);

	<T> void process(String key, OptionInstance<T> option);

	static void accept(Options options, OptionsVisitor visitor) {
		try {
			Class<?> fieldAccess = Class.forName("net.minecraft.client.Options$FieldAccess", false, Options.class.getClassLoader());
			Object proxy = Proxy.newProxyInstance(Options.class.getClassLoader(), new Class<?>[] {fieldAccess}, (instance, method, args) -> {
				Method target = method.getDeclaringClass() == Object.class ? method : OptionsVisitor.class.getMethod(method.getName(), method.getParameterTypes());

				try {
					return target.invoke(visitor, args);
				} catch (InvocationTargetException e) {
					throw e.getCause();
				}
			});
			Method processOptions = Options.class.getDeclaredMethod("processOptions", fieldAccess);
			processOptions.setAccessible(true);
			processOptions.invoke(options, proxy);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();

			if (cause instanceof RuntimeException runtimeException) {
				throw runtimeException;
			}

			if (cause instanceof Error error) {
				throw error;
			}

			throw new RuntimeException(cause);
		} catch (ReflectiveOperationException e) {
			throw new RuntimeException(e);
		}
	}
}
