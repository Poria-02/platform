package cn.poria.commom.kafka;

import cn.poria.common.core.config.RedissonConfig;
import cn.poria.common.core.util.SpringContextHolder;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.errors.InvalidTopicException;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.AcknowledgingMessageListener;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.util.backoff.FixedBackOff;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 使用 Spring Boot 的 Kafka 客户端，兼容平台原有的生产者配置和 Bean 名称。
 */
@AutoConfiguration(after = {org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration.class, RedissonConfig.class})
@Profile("kafka")
public class KafkaAutoConfiguration implements SmartInitializingSingleton, DisposableBean {

    static final String TEMPLATE_BEAN_NAME = "poriaKafkaTemplate";
    private static final String PRODUCER = "spring.kafka.producer.";
    private static final String LEGACY_PRODUCER = "spring.kafka.poria-producer.";

    private final ConfigurableListableBeanFactory beanFactory;
    private KafkaTemplate<String, String> legacyTemplate;

    public KafkaAutoConfiguration(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    @Bean
    public static BeanFactoryPostProcessor poriaKafkaAliases() {
        return factory -> {
            registerAlias(factory, ProducerFactory.class, "kafkaProducerFactory", "poriaProducerFactory");
            registerAlias(factory, KafkaTemplate.class, "kafkaTemplate", TEMPLATE_BEAN_NAME);
        };
    }

    private static void registerAlias(ConfigurableListableBeanFactory factory, Class<?> type,
                                      String defaultName, String alias) {
        if (factory.containsBean(alias)) {
            return;
        }
        List<String> candidates = Arrays.asList(factory.getBeanNamesForType(type, true, false));
        if (candidates.contains(defaultName)) {
            factory.registerAlias(defaultName, alias);
            return;
        }
        if (candidates.size() > 1) {
            candidates = candidates.stream().filter(factory::containsBeanDefinition)
                    .filter(name -> factory.getMergedBeanDefinition(name).isPrimary()).toList();
        }
        if (candidates.size() == 1) {
            factory.registerAlias(candidates.getFirst(), alias);
        }
    }

    @Bean
    public static BeanFactoryPostProcessor poriaLegacyProducerProperties(ConfigurableEnvironment environment) {
        return factory -> {
            String sourceName = KafkaAutoConfiguration.class.getName() + ".legacyProducer";
            environment.getPropertySources().remove(sourceName);
            Map<String, Object> overrides = new HashMap<>();
            copyLegacyProperty(environment, overrides, ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, "key-serializer");
            copyLegacyProperty(environment, overrides, ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, "value-serializer");
            copyLegacyProperty(environment, overrides, CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "security.protocol");
            copyLegacyProperty(environment, overrides, SaslConfigs.SASL_MECHANISM, "properties.sasl.mechanism");
            copyLegacyProperty(environment, overrides, SaslConfigs.SASL_JAAS_CONFIG, "properties.sasl.jaas.config");
            copyLegacyProperty(environment, overrides, ProducerConfig.MAX_REQUEST_SIZE_CONFIG, "properties.max.request.size");
            if (!overrides.isEmpty()) {
                environment.getPropertySources().addFirst(new MapPropertySource(sourceName, overrides));
            }
        };
    }

    private static void copyLegacyProperty(ConfigurableEnvironment environment, Map<String, Object> overrides,
                                           String kafkaKey, String bootKey) {
        String dotted = "properties." + kafkaKey;
        String indexed = "properties[" + kafkaKey + "]";
        // 按配置源优先级查找，同一来源优先使用标准键。这样外置旧配置仍能覆盖随包默认值。
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
            if (findProperty(source, PRODUCER + bootKey, PRODUCER + indexed, PRODUCER + dotted,
                    "spring.kafka." + bootKey, "spring.kafka." + indexed, "spring.kafka." + dotted) != null) {
                return;
            }
            ConfigurationProperty legacy = findProperty(source, LEGACY_PRODUCER + bootKey,
                    LEGACY_PRODUCER + indexed, LEGACY_PRODUCER + dotted);
            if (legacy != null) {
                overrides.put(PRODUCER + indexed, legacy.getValue());
                if (!bootKey.startsWith("properties.")) {
                    overrides.put(PRODUCER + bootKey, legacy.getValue());
                }
                return;
            }
        }
    }

    private static ConfigurationProperty findProperty(ConfigurationPropertySource source, String... names) {
        for (String name : names) {
            ConfigurationProperty property = source.getConfigurationProperty(ConfigurationPropertyName.of(name));
            if (property != null) {
                return property;
            }
        }
        return null;
    }

    @Bean(destroyMethod = "close")
    @Lazy
    @ConditionalOnSingleCandidate(KafkaAdmin.class)
    @ConditionalOnMissingBean(Admin.class)
    public Admin poriaKafkaAdminClient(KafkaAdmin kafkaAdmin) {
        return Admin.create(kafkaAdmin.getConfigurationProperties());
    }

    @Bean(destroyMethod = "close")
    @Lazy
    @ConditionalOnSingleCandidate(RedissonClient.class)
    KafkaDelayRelay poriaKafkaDelayRelay(RedissonClient redis,
            @Qualifier(TEMPLATE_BEAN_NAME) KafkaTemplate<String, String> template,
            @Value("${poria.kafka.delay.queue-name:poria:kafka:delay}") String queueName) {
        return new KafkaDelayRelay(redis, template, queueName, Clock.systemUTC());
    }

    /** Redis 成功接收后，提交 Kafka 延时主题的消费进度。 */
    @Bean
    @ConditionalOnBean(KafkaDelayRelay.class)
    @ConditionalOnSingleCandidate(ConsumerFactory.class)
    public KafkaMessageListenerContainer<String, String> poriaKafkaDelayListener(
            ConsumerFactory<? super String, ? super String> consumerFactory,
            ObjectProvider<KafkaDelayRelay> relay,
            @Value("${spring.kafka.listener.auto-startup:true}") boolean autoStartup) {
        ContainerProperties listener = new ContainerProperties(KafkaDelayRelay.TOPIC);
        listener.setGroupId("poria-delay-relay");
        listener.setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
        listener.setPollTimeout(500L);
        Properties consumer = new Properties();
        consumer.setProperty(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false");
        consumer.setProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumer.setProperty(ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed");
        consumer.setProperty(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        consumer.setProperty(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        listener.setKafkaConsumerProperties(consumer);
        listener.setMessageListener((AcknowledgingMessageListener<String, String>)
                (record, acknowledgment) -> relay.getObject().onMessage(record, acknowledgment));

        KafkaMessageListenerContainer<String, String> container = new KafkaMessageListenerContainer<>(consumerFactory, listener);
        DefaultErrorHandler retry = new DefaultErrorHandler(new FixedBackOff(1000L, FixedBackOff.UNLIMITED_ATTEMPTS));
        // 无法解析的消息记录错误后跳过。Redis 写入失败时保留 Kafka 进度并重试。
        retry.setClassifications(Map.of(InvalidTopicException.class, false, MessageConversionException.class, false), true);
        retry.setCommitRecovered(true);
        retry.setAckAfterHandle(false);
        container.setCommonErrorHandler(retry);
        container.setAutoStartup(autoStartup && beanFactory.containsBean(TEMPLATE_BEAN_NAME));
        return container;
    }

    /** 独立轮询 Redis 到期消息，沿用延时监听器的启停状态。 */
    @Bean
    @ConditionalOnBean(name = "poriaKafkaDelayListener")
    ScheduledTaskRegistrar poriaKafkaDelayForwarder(
            @Qualifier("poriaKafkaDelayListener") KafkaMessageListenerContainer<String, String> listener,
            ObjectProvider<KafkaDelayRelay> relay) {
        ScheduledTaskRegistrar scheduler = new ScheduledTaskRegistrar();
        scheduler.addFixedDelayTask(() -> {
            if (listener.isRunning()) {
                relay.getObject().forwardReady();
            }
        }, Duration.ofSeconds(1));
        return scheduler;
    }

    @SuppressWarnings({"unchecked", "deprecation"})
    static KafkaTemplate<String, String> defaultTemplate() {
        KafkaTemplate<String, String> template = KafkaUtil.kafkaTemplate;
        if (template != null) {
            return template;
        }
        ApplicationContext context = SpringContextHolder.getApplicationContext();
        if (context == null || !context.containsBean(TEMPLATE_BEAN_NAME)) {
            throw new IllegalStateException("默认 Kafka 模板尚未装配，请先启用 kafka 配置");
        }
        return context.getBean(TEMPLATE_BEAN_NAME, KafkaTemplate.class);
    }

    // 旧版静态字段跟随默认模板的生命周期。
    @Override
    @SuppressWarnings({"unchecked", "deprecation"})
    public void afterSingletonsInstantiated() {
        if (beanFactory.containsBean(TEMPLATE_BEAN_NAME)) {
            legacyTemplate = beanFactory.getBean(TEMPLATE_BEAN_NAME, KafkaTemplate.class);
            KafkaUtil.kafkaTemplate = legacyTemplate;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void destroy() {
        if (KafkaUtil.kafkaTemplate == legacyTemplate) {
            KafkaUtil.kafkaTemplate = null;
        }
    }
}
