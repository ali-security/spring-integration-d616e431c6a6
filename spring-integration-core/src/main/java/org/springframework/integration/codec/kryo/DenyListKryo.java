/*
 * Copyright 2020 the original author or authors.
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.KryoException;
import com.esotericsoftware.kryo.Registration;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.util.DefaultClassResolver;

/**
 * A {@link Kryo} that refuses to deserialize known gadget classes when their name is
 * read from the input, i.e. when the type was chosen by whoever produced the bytes
 * instead of being registered by the application. Classes registered explicitly
 * (for example with a {@link KryoRegistrar}) are trusted and not checked, and
 * serialization is not affected.
 * <p>
 * A class is denied when it, or any of its superclasses, is on the built-in list or
 * in a denied package. The {@value #DENY_LIST_PROPERTY} system property adds more
 * comma-separated entries: an entry ending with {@code .} or {@code *} denies every
 * class whose name starts with it, any other entry denies that exact class (and its
 * subclasses). The property is read when each pooled {@link Kryo} is created.
 */
final class DenyListKryo extends Kryo {

	static final String DENY_LIST_PROPERTY = "spring.integration.kryo.denyList";

	private static final Set<String> DENIED_CLASSES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
			// JDK
			"com.sun.deploy.security.ruleset.DRSHelper",
			"com.sun.jndi.rmi.registry.BindingEnumeration",
			"com.sun.jndi.toolkit.dir.LazySearchEnumerationImpl",
			"com.sun.org.apache.bcel.internal.util.ClassLoader",
			"com.sun.org.apache.xalan.internal.lib.sql.JNDIConnectionPool",
			"com.sun.org.apache.xalan.internal.xsltc.trax.TemplatesImpl",
			"com.sun.org.apache.xalan.internal.xsltc.trax.TrAXFilter",
			"com.sun.org.apache.xpath.internal.objects.XString",
			"com.sun.rowset.JdbcRowSetImpl",
			"java.beans.EventHandler",
			"java.lang.ClassLoader",
			"java.lang.ProcessBuilder",
			"java.lang.Runtime",
			"java.rmi.server.RemoteObjectInvocationHandler",
			"java.rmi.server.UnicastRemoteObject",
			"java.util.ServiceLoader$LazyIterator",
			"java.util.logging.FileHandler",
			"javax.imageio.ImageIO$ContainsFilter",
			"javax.imageio.spi.FilterIterator",
			"javax.management.BadAttributeValueExpException",
			"javax.management.openmbean.CompositeDataInvocationHandler",
			"javax.script.ScriptEngineManager",
			"javax.swing.JEditorPane",
			"javax.swing.JTextPane",
			"javax.swing.UIDefaults$ProxyLazyValue",
			"sun.misc.Service$LazyIterator",
			"sun.reflect.annotation.AnnotationInvocationHandler",
			"sun.rmi.server.UnicastRef",
			"sun.rmi.server.UnicastRef2",
			"sun.swing.SwingLazyValue",
			// Spring
			"org.springframework.aop.aspectj.annotation.BeanFactoryAspectInstanceFactory",
			"org.springframework.aop.aspectj.autoproxy.AspectJAwareAdvisorAutoProxyCreator$PartiallyComparableAdvisorHolder",
			"org.springframework.aop.config.MethodLocatingFactoryBean",
			"org.springframework.aop.framework.JdkDynamicAopProxy",
			"org.springframework.aop.support.AbstractBeanFactoryPointcutAdvisor",
			"org.springframework.aop.support.AbstractPointcutAdvisor",
			"org.springframework.aop.support.DefaultBeanFactoryPointcutAdvisor",
			"org.springframework.beans.factory.ObjectFactory",
			"org.springframework.beans.factory.config.BeanReferenceFactoryBean",
			"org.springframework.beans.factory.config.PropertyPathFactoryBean",
			"org.springframework.beans.factory.support.AutowireUtils$ObjectFactoryDelegatingInvocationHandler",
			"org.springframework.context.support.AbstractApplicationContext",
			"org.springframework.core.SerializableTypeWrapper$MethodInvokeTypeProvider",
			"org.springframework.jndi.support.SimpleJndiBeanFactory",
			"org.springframework.transaction.jta.JtaTransactionManager",
			// Third party
			"br.com.anteros.dbcp.AnterosDBCPConfig",
			"br.com.anteros.dbcp.AnterosDBCPDataSource",
			"ch.qos.logback.core.db.DriverManagerConnectionSource",
			"ch.qos.logback.core.db.JNDIConnectionSource",
			"clojure.core$comp",
			"clojure.core$constantly",
			"clojure.inspector.proxy$javax.swing.table.AbstractTableModel$ff19274a",
			"clojure.main$eval_opt",
			"com.caucho.config.types.ResourceRef",
			"com.caucho.naming.QName",
			"com.ibatis.sqlmap.engine.transaction.jta.JtaTransactionConfig",
			"com.mysql.cj.jdbc.admin.MiniAdmin",
			"com.newrelic.agent.deps.ch.qos.logback.core.db.DriverManagerConnectionSource",
			"com.newrelic.agent.deps.ch.qos.logback.core.db.JNDIConnectionSource",
			"com.nqadmin.rowset.JdbcRowSetImpl",
			"com.oracle.wls.shaded.org.apache.xalan.lib.sql.JNDIConnectionPool",
			"com.p6spy.engine.spy.P6DataSource",
			"com.pastdev.httpcomponents.configuration.JndiConfiguration",
			"com.rometools.rome.feed.impl.EqualsBean",
			"com.rometools.rome.feed.impl.ObjectBean",
			"com.rometools.rome.feed.impl.ToStringBean",
			"com.sun.syndication.feed.impl.EqualsBean",
			"com.sun.syndication.feed.impl.ObjectBean",
			"com.sun.syndication.feed.impl.ToStringBean",
			"com.vaadin.data.util.NestedMethodProperty",
			"com.vaadin.data.util.PropertysetItem",
			"com.zaxxer.hikari.HikariConfig",
			"com.zaxxer.hikari.HikariDataSource",
			"flex.messaging.util.concurrent.AsynchBeansWorkManagerExecutor",
			"jodd.db.connection.DataSourceConnectionProvider",
			"net.sf.ehcache.hibernate.EhcacheJtaTransactionManagerLookup",
			"net.sf.ehcache.transaction.manager.DefaultTransactionManagerLookup",
			"net.sf.ehcache.transaction.manager.selector.GenericJndiSelector",
			"net.sf.ehcache.transaction.manager.selector.GlassfishSelector",
			"oadd.org.apache.commons.dbcp.cpdsadapter.DriverAdapterCPDS",
			"oadd.org.apache.commons.dbcp.datasources.PerUserPoolDataSource",
			"oadd.org.apache.commons.dbcp.datasources.SharedPoolDataSource",
			"oadd.org.apache.xalan.lib.sql.JNDIConnectionPool",
			"oracle.jdbc.connector.OracleManagedConnectionFactory",
			"oracle.jdbc.rowset.OracleJDBCRowSet",
			"oracle.jms.AQjmsQueueConnectionFactory",
			"oracle.jms.AQjmsTopicConnectionFactory",
			"oracle.jms.AQjmsXAConnectionFactory",
			"oracle.jms.AQjmsXAQueueConnectionFactory",
			"oracle.jms.AQjmsXATopicConnectionFactory",
			"org.aoju.bus.proxy.provider.RmiProvider",
			"org.aoju.bus.proxy.provider.remoting.RmiProvider",
			"org.apache.activemq.ActiveMQConnectionFactory",
			"org.apache.activemq.ActiveMQXAConnectionFactory",
			"org.apache.activemq.jms.pool.JcaPooledConnectionFactory",
			"org.apache.activemq.jms.pool.XaPooledConnectionFactory",
			"org.apache.activemq.pool.JcaPooledConnectionFactory",
			"org.apache.activemq.pool.PooledConnectionFactory",
			"org.apache.activemq.pool.XaPooledConnectionFactory",
			"org.apache.activemq.spring.ActiveMQConnectionFactory",
			"org.apache.activemq.spring.ActiveMQXAConnectionFactory",
			"org.apache.aries.transaction.jms.RecoverablePooledConnectionFactory",
			"org.apache.aries.transaction.jms.internal.XaPooledConnectionFactory",
			"org.apache.axis2.jaxws.spi.handler.HandlerResolverImpl",
			"org.apache.axis2.transport.jms.JMSOutTransportInfo",
			"org.apache.click.control.Column$ColumnComparator",
			"org.apache.commons.beanutils.BeanComparator",
			"org.apache.commons.collections.comparators.TransformingComparator",
			"org.apache.commons.collections4.comparators.TransformingComparator",
			"org.apache.commons.configuration.JNDIConfiguration",
			"org.apache.commons.configuration2.JNDIConfiguration",
			"org.apache.commons.dbcp.cpdsadapter.DriverAdapterCPDS",
			"org.apache.commons.dbcp.datasources.PerUserPoolDataSource",
			"org.apache.commons.dbcp.datasources.SharedPoolDataSource",
			"org.apache.commons.dbcp2.cpdsadapter.DriverAdapterCPDS",
			"org.apache.commons.dbcp2.datasources.PerUserPoolDataSource",
			"org.apache.commons.dbcp2.datasources.SharedPoolDataSource",
			"org.apache.commons.fileupload.disk.DiskFileItem",
			"org.apache.commons.jelly.impl.Embedded",
			"org.apache.commons.proxy.provider.remoting.RmiProvider",
			"org.apache.cxf.jaxrs.provider.XSLTJaxbProvider",
			"org.apache.hadoop.shaded.com.zaxxer.hikari.HikariConfig",
			"org.apache.ibatis.datasource.jndi.JndiDataSourceFactory",
			"org.apache.ibatis.parsing.XPathParser",
			"org.apache.ignite.cache.jta.jndi.CacheJndiTmFactory",
			"org.apache.ignite.cache.jta.jndi.CacheJndiTmLookup",
			"org.apache.log4j.receivers.db.DriverManagerConnectionSource",
			"org.apache.log4j.receivers.db.JNDIConnectionSource",
			"org.apache.myfaces.el.CompositeComponentExpressionHolder",
			"org.apache.myfaces.view.facelets.el.ValueExpressionMethodExpression",
			"org.apache.openjpa.ee.JNDIManagedRuntime",
			"org.apache.openjpa.ee.RegistryManagedRuntime",
			"org.apache.openjpa.ee.WASRegistryManagedRuntime",
			"org.apache.shiro.jndi.JndiObjectFactory",
			"org.apache.shiro.realm.jndi.JndiRealmFactory",
			"org.apache.tomcat.dbcp.dbcp.cpdsadapter.DriverAdapterCPDS",
			"org.apache.tomcat.dbcp.dbcp.datasources.PerUserPoolDataSource",
			"org.apache.tomcat.dbcp.dbcp.datasources.SharedPoolDataSource",
			"org.apache.tomcat.dbcp.dbcp2.BasicDataSource",
			"org.apache.tomcat.dbcp.dbcp2.cpdsadapter.DriverAdapterCPDS",
			"org.apache.tomcat.dbcp.dbcp2.datasources.PerUserPoolDataSource",
			"org.apache.tomcat.dbcp.dbcp2.datasources.SharedPoolDataSource",
			"org.apache.wicket.util.upload.DiskFileItem",
			"org.apache.xalan.lib.sql.JNDIConnectionPool",
			"org.apache.xalan.xsltc.trax.TemplatesImpl",
			"org.apache.xbean.naming.context.ContextUtil$ReadOnlyBinding",
			"org.apache.xbean.propertyeditor.JndiConverter",
			"org.arrah.framework.rdbms.UpdatableJdbcRowsetImpl",
			"org.aspectj.weaver.tools.cache.SimpleCache$StoreableCachingMap",
			"org.codehaus.groovy.runtime.ConversionHandler",
			"org.codehaus.groovy.runtime.ConvertedClosure",
			"org.codehaus.groovy.runtime.MethodClosure",
			"org.docx4j.org.apache.xalan.lib.sql.JNDIConnectionPool",
			"org.hibernate.engine.spi.TypedValue",
			"org.hibernate.jmx.StatisticsService",
			"org.hibernate.property.BasicPropertyAccessor$BasicGetter",
			"org.hibernate.property.access.spi.GetterMethodImpl",
			"org.hibernate.tuple.component.AbstractComponentTuplizer",
			"org.hibernate.tuple.component.PojoComponentTuplizer",
			"org.jboss.util.propertyeditor.DocumentEditor",
			"org.jdom.transform.XSLTransformer",
			"org.jdom2.transform.XSLTransformer",
			"org.jsecurity.realm.jndi.JndiRealmFactory",
			"org.quartz.utils.JNDIConnectionProvider",
			"org.slf4j.ext.EventData")));

	private static final List<String> DENIED_PACKAGES = Collections.unmodifiableList(Arrays.asList(
			"bsh.",
			"com.mchange.v2.c3p0.",
			"org.apache.commons.collections.functors.",
			"org.apache.commons.collections4.functors.",
			"org.jboss.interceptor.",
			"org.jboss.weld.interceptor.",
			"org.mozilla.javascript.",
			"org.python.core."));

	private final Set<String> extraDeniedClasses = new HashSet<>();

	private final List<String> extraDeniedPrefixes = new ArrayList<>();

	private final Map<Class<?>, Boolean> deniedCache = new HashMap<>();

	DenyListKryo() {
		String extra = System.getProperty(DENY_LIST_PROPERTY);
		if (extra != null) {
			for (String entry : extra.split(",")) {
				String name = entry.trim();
				if (name.endsWith("*")) {
					name = name.substring(0, name.length() - 1);
					if (!name.isEmpty()) {
						this.extraDeniedPrefixes.add(name);
					}
				}
				else if (name.endsWith(".")) {
					this.extraDeniedPrefixes.add(name);
				}
				else if (!name.isEmpty()) {
					this.extraDeniedClasses.add(name);
				}
			}
		}
	}

	@Override
	public Registration readClass(Input input) {
		Registration registration = super.readClass(input);
		// Only types resolved by the name written in the input; explicit registrations have an id.
		if (registration != null && registration.getId() == DefaultClassResolver.NAME) {
			Class<?> type = registration.getType();
			// Elements of an array of a final class are read without their class name.
			while (type.isArray()) {
				type = type.getComponentType();
			}
			if (isDenied(type)) {
				throw new KryoException("Class is not allowed to be deserialized: " + registration.getType().getName()
						+ "\nNote: if this class is trusted, register it explicitly, e.g. with a KryoClassListRegistrar.");
			}
		}
		return registration;
	}

	private boolean isDenied(Class<?> type) {
		Boolean denied = this.deniedCache.get(type);
		if (denied == null) {
			denied = false;
			for (Class<?> cls = type; cls != null && cls != Object.class; cls = cls.getSuperclass()) {
				if (isDenied(cls.getName())) {
					denied = true;
					break;
				}
			}
			this.deniedCache.put(type, denied);
		}
		return denied;
	}

	private boolean isDenied(String className) {
		if (DENIED_CLASSES.contains(className) || this.extraDeniedClasses.contains(className)) {
			return true;
		}
		for (String prefix : DENIED_PACKAGES) {
			if (className.startsWith(prefix)) {
				return true;
			}
		}
		for (String prefix : this.extraDeniedPrefixes) {
			if (className.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

}
