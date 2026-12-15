/*
 * Copyright 2015-2019 the original author or authors.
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

package org.springframework.integration.codec.kryo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.assertj.core.data.Offset;
import org.junit.Test;

import org.springframework.integration.support.MessageBuilder;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.GenericMessage;

import com.esotericsoftware.kryo.KryoException;

/**
 * @author David Turanski
 * @author Artem Bilan
 *
 * @since 4.2
 */
public class KryoCodecTests {

	@Test
	public void testStringSerialization() throws IOException {
		String str = "hello";
		PojoCodec codec = new PojoCodec();
		ByteArrayOutputStream bos = new ByteArrayOutputStream();

		codec.encode(str, bos);

		String s2 = codec.decode(bos.toByteArray(), String.class);
		assertThat(s2).isEqualTo(str);
	}

	@Test
	public void testSerializationWithStreams() throws IOException {
		String str = "hello";
		File file = new File("test.ser");
		PojoCodec codec = new PojoCodec();
		FileOutputStream fos = new FileOutputStream(file);
		codec.encode(str, fos);
		fos.close();

		FileInputStream fis = new FileInputStream(file);
		String s2 = codec.decode(fis, String.class);
		file.delete();
		assertThat(s2).isEqualTo(str);
	}

	@Test
	public void testPojoSerialization() throws IOException {
		PojoCodec codec = new PojoCodec();
		SomeClassWithNoDefaultConstructors foo = new SomeClassWithNoDefaultConstructors("foo", 123);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		codec.encode(foo, bos);
		Object foo2 = codec.decode(bos.toByteArray(), SomeClassWithNoDefaultConstructors.class);
		assertThat(foo2).isEqualTo(foo);
	}

	@Test
	public void testPrimitiveSerialization() throws IOException {
		PojoCodec codec = new PojoCodec();

		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		codec.encode(true, bos);
		boolean b = codec.decode(bos.toByteArray(), Boolean.class);
		assertThat(b).isEqualTo(true);
		b = codec.decode(bos.toByteArray(), boolean.class);
		assertThat(b).isEqualTo(true);

		bos = new ByteArrayOutputStream();
		codec.encode(3.14159, bos);

		double d = codec.decode(bos.toByteArray(), double.class);
		assertThat(d).isCloseTo(3.14159, Offset.offset(0.00001));

		bos = new ByteArrayOutputStream();
		codec.encode(3.14159, bos);

		d = codec.decode(bos.toByteArray(), Double.class);
		assertThat(d).isCloseTo(3.14159, Offset.offset(0.00001));

	}

	@Test
	public void testMapSerialization() throws IOException {
		PojoCodec codec = new PojoCodec();
		Map<String, Integer> map = new HashMap<>();
		map.put("one", 1);
		map.put("two", 2);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		codec.encode(map, bos);
		Map<?, ?> m2 = (Map<?, ?>) codec.decode(bos.toByteArray(), HashMap.class);
		assertThat(m2.size()).isEqualTo(2);
		assertThat(m2.get("one")).isEqualTo(1);
		assertThat(m2.get("two")).isEqualTo(2);
	}

	@Test
	public void testComplexObjectSerialization() throws IOException {
		PojoCodec codec = new PojoCodec();
		Foo foo = new Foo();
		foo.put("one", 1);
		foo.put("two", 2);
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		codec.encode(foo, bos);

		Foo foo2 = codec.decode(bos.toByteArray(), Foo.class);
		assertThat(foo2.get("one")).isEqualTo(1);
		assertThat(foo2.get("two")).isEqualTo(2);
	}

	@Test
	public void testDeniedTypeIsRejectedOnDecode() throws IOException {
		PojoCodec codec = new PojoCodec();
		Map<String, Object> map = new HashMap<>();
		map.put("gadget", new ProcessBuilder("touch", "/tmp/pwned"));
		byte[] bytes = codec.encode(map);
		assertThatExceptionOfType(KryoException.class)
				.isThrownBy(() -> codec.decode(bytes, HashMap.class))
				.withMessageContaining("Class is not allowed to be deserialized: java.lang.ProcessBuilder");
	}

	@Test
	public void testDeniedArrayTypeIsRejectedOnDecode() throws IOException {
		PojoCodec codec = new PojoCodec();
		Map<String, Object> map = new HashMap<>();
		map.put("gadgets", new ProcessBuilder[] { new ProcessBuilder("touch", "/tmp/pwned") });
		byte[] bytes = codec.encode(map);
		assertThatExceptionOfType(KryoException.class)
				.isThrownBy(() -> codec.decode(bytes, HashMap.class))
				.withMessageContaining("Class is not allowed to be deserialized: [Ljava.lang.ProcessBuilder;");
	}

	@Test
	public void testExplicitlyRegisteredDeniedTypeIsAllowed() throws IOException {
		PojoCodec codec = new PojoCodec(new KryoClassListRegistrar(Collections.singletonList(ProcessBuilder.class)));
		Map<String, Object> map = new HashMap<>();
		map.put("trusted", new ProcessBuilder("echo", "hello"));
		Map<?, ?> decoded = codec.decode(codec.encode(map), HashMap.class);
		assertThat(((ProcessBuilder) decoded.get("trusted")).command()).containsExactly("echo", "hello");
	}

	@Test
	public void testMessageWithDeniedHeaderValueIsRejectedOnDecode() throws IOException {
		MessageCodec codec = new MessageCodec();
		Message<String> message = MessageBuilder.withPayload("foo")
				.setHeader("bar", "baz")
				.build();
		Message<?> decoded = codec.decode(codec.encode(message), GenericMessage.class);
		assertThat(decoded.getPayload()).isEqualTo("foo");
		assertThat(decoded.getHeaders().get("bar")).isEqualTo("baz");

		byte[] bytes = codec.encode(MessageBuilder.withPayload("foo")
				.setHeader("gadget", new ProcessBuilder("touch", "/tmp/pwned"))
				.build());
		assertThatExceptionOfType(KryoException.class)
				.isThrownBy(() -> codec.decode(bytes, GenericMessage.class))
				.withMessageContaining("Class is not allowed to be deserialized: java.lang.ProcessBuilder");
	}

	@Test
	public void testUnlistedPojoRoundTripsWithoutRegistration() throws IOException {
		PojoCodec codec = new PojoCodec();
		Map<String, Object> map = new HashMap<>();
		map.put("child", new CustomChild());
		Map<?, ?> decoded = codec.decode(codec.encode(map), HashMap.class);
		assertThat(((CustomChild) decoded.get("child")).getValue()).isEqualTo("foo");
	}

	@Test
	public void testDenyListPropertyDeniesClassAndSubclasses() throws IOException {
		System.setProperty(DenyListKryo.DENY_LIST_PROPERTY, " com.example.Unused , " + CustomBase.class.getName());
		try {
			PojoCodec codec = new PojoCodec();
			Map<String, Object> map = new HashMap<>();
			map.put("child", new CustomChild());
			byte[] bytes = codec.encode(map);
			assertThatExceptionOfType(KryoException.class)
					.isThrownBy(() -> codec.decode(bytes, HashMap.class))
					.withMessageContaining("Class is not allowed to be deserialized: " + CustomChild.class.getName());
		}
		finally {
			System.clearProperty(DenyListKryo.DENY_LIST_PROPERTY);
		}
	}

	@Test
	public void testDenyListPropertyDeniesPrefix() throws IOException {
		System.setProperty(DenyListKryo.DENY_LIST_PROPERTY, KryoCodecTests.class.getName() + "$Custom*");
		try {
			PojoCodec codec = new PojoCodec();
			Map<String, Object> map = new HashMap<>();
			map.put("base", new CustomBase());
			byte[] bytes = codec.encode(map);
			assertThatExceptionOfType(KryoException.class)
					.isThrownBy(() -> codec.decode(bytes, HashMap.class))
					.withMessageContaining("Class is not allowed to be deserialized: " + CustomBase.class.getName());
		}
		finally {
			System.clearProperty(DenyListKryo.DENY_LIST_PROPERTY);
		}
	}

	static class CustomBase {

		private String value = "foo";

		public String getValue() {
			return this.value;
		}

	}

	static class CustomChild extends CustomBase {

	}

	static class SomeClassWithNoDefaultConstructors {

		private String val1;

		private int val2;

		SomeClassWithNoDefaultConstructors(String val1, int val2) {
			this.val1 = val1;
			this.val2 = val2;
		}

		@Override
		public boolean equals(Object other) {
			if (!(other instanceof SomeClassWithNoDefaultConstructors)) {
				return false;
			}
			SomeClassWithNoDefaultConstructors that = (SomeClassWithNoDefaultConstructors) other;
			return (this.val1.equals(that.val1) && this.val2 == that.val2);
		}

		@Override
		public int hashCode() {
			int result = this.val1.hashCode();
			result = 31 * result + this.val2;
			return result;
		}

	}

	static class Foo {

		private Map<Object, Object> map;

		Foo() {
			this.map = new HashMap<>();
		}

		public void put(Object key, Object value) {
			this.map.put(key, value);
		}

		public Object get(Object key) {
			return this.map.get(key);
		}

	}

}
