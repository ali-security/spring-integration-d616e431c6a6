/*
 * Copyright 2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.integration.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.integration.json.JsonToObjectTransformerHeaderTypeTests.assertRejected;
import static org.springframework.integration.json.JsonToObjectTransformerHeaderTypeTests.msg;

import org.junit.jupiter.api.Test;

import org.springframework.integration.mapping.support.JsonHeaders;
import org.springframework.integration.support.MessageBuilder;
import org.springframework.integration.transformer.MessageTransformationException;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.GenericMessage;

/**
 * Tests for the trusted packages restriction applied to the target type resolved from the
 * {@link JsonHeaders} type id headers of an (untrusted) request message.
 * <p>
 * The first three tests are those of the upstream class (spring-integration 9e46080e94). Three
 * differences: this version accepts every type that is not denied unless
 * {@link JsonToObjectTransformer#setTrustedPackages(String...)} is called, so the rejection
 * test runs in that strict mode; {@code getPackage().getName()} replaces the Java 9
 * {@code getPackageName()}; and AssertJ 3.14, which this version builds with, has no
 * {@code havingCause()}, so {@code withCauseInstanceOf(...)} and a message check on the cause
 * express the same assertion. The others cover the deny-list and the opt-in allow-list.
 *
 * @author Uwez Khan
 *
 * @since 5.5.22
 */
public class JsonToObjectTransformerTrustedPackagesTests {

	private static final String PERSON = JsonToObjectTransformerHeaderTypeTests.Person.class.getName();

	private static final String OTHER = org.springframework.util.StopWatch.class.getName();

	@Test
	void typeIdHeaderFromUntrustedPackageIsRejected() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		// Upstream rejects this with the default settings; here the allow-list is the opt-in strict mode.
		transformer.setTrustedPackages("com.example.trusted");
		Message<?> message =
				MessageBuilder.withPayload("{\"name\":\"John\"}")
						.setHeader(JsonHeaders.TYPE_ID, UntrustedPojo.class.getName())
						.build();

		assertThatExceptionOfType(MessageTransformationException.class)
				.isThrownBy(() -> transformer.transform(message))
				.withCauseInstanceOf(IllegalArgumentException.class)
				.satisfies((ex) -> assertThat(ex.getCause()).hasMessageContaining("is not in the trusted packages"));
	}

	@Test
	void typeIdHeaderIsAcceptedWhenItsPackageIsTrusted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		transformer.setTrustedPackages(getClass().getPackage().getName());
		Message<?> message =
				MessageBuilder.withPayload("{\"name\":\"John\"}")
						.setHeader(JsonHeaders.TYPE_ID, UntrustedPojo.class.getName())
						.build();

		Message<?> result = transformer.transform(message);

		assertThat(result.getPayload())
				.isInstanceOfSatisfying(UntrustedPojo.class,
						(pojo) -> assertThat(pojo.getName()).isEqualTo("John"));
	}

	@Test
	void explicitlyConfiguredTargetTypeIsNotRestricted() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer(UntrustedPojo.class);
		Message<?> result = transformer.transform(new GenericMessage<>("{\"name\":\"John\"}"));

		assertThat(result.getPayload())
				.isInstanceOfSatisfying(UntrustedPojo.class,
						(pojo) -> assertThat(pojo.getName()).isEqualTo("John"));
	}

	@Test
	public void deniedPackagesCanBeExtended() {
		JsonToObjectTransformer transformer = new JsonToObjectTransformer();
		transformer.setDeniedPackages(JsonToObjectTransformerHeaderTypeTests.class.getPackage().getName());
		assertRejected(transformer, msg("{}", PERSON), "denied");
	}

	@Test
	public void trustedPackagesIsAnOptInAllowListOffByDefault() {
		// default: an application class from any package is accepted
		JsonToObjectTransformer byDefault = new JsonToObjectTransformer();
		assertThat(byDefault.transform(msg("{}", OTHER))).isNotNull();

		JsonToObjectTransformer strict = new JsonToObjectTransformer();
		strict.setTrustedPackages(JsonToObjectTransformerHeaderTypeTests.class.getPackage().getName());
		assertThat(((Message<?>) strict.transform(msg("{\"name\":\"a\"}", PERSON))).getPayload())
				.isInstanceOf(JsonToObjectTransformerHeaderTypeTests.Person.class);
		assertThat(((Message<?>) strict.transform(msg("[]", "java.util.ArrayList"))).getPayload()).isNotNull();
		assertRejected(strict, msg("{}", OTHER), "not in the trusted packages");

		// "*" goes back to the default
		strict.setTrustedPackages("*");
		assertThat(strict.transform(msg("{}", OTHER))).isNotNull();
	}

	@Test
	public void deniedStillWinsInStrictMode() {
		JsonToObjectTransformer strict = new JsonToObjectTransformer();
		strict.setTrustedPackages("com.sun");
		assertRejected(strict, msg("{}", "com.sun.rowset.JdbcRowSetImpl"), "denied");
	}

	/**
	 * A POJO whose package ({@code org.springframework.integration.json}) is not part of the
	 * default trusted packages, standing in for an attacker-chosen deserialization target.
	 */
	public static class UntrustedPojo {

		private String name;

		public String getName() {
			return this.name;
		}

		public void setName(String name) {
			this.name = name;
		}

	}

}
