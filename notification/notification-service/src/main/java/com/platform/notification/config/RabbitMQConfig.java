package com.platform.notification.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class RabbitMQConfig {

    @Value("${app.rabbitmq.exchange}")
    private String exchangeName;

    @Value("${app.rabbitmq.queues.email-notifications}")
    private String emailQueue;

    @Value("${app.rabbitmq.queues.webhook-notifications}")
    private String webhookQueue;

    @Value("${app.rabbitmq.queues.dead-letter}")
    private String deadLetterQueue;

    @Value("${app.rabbitmq.routing-keys.all-user-events}")
    private String allUserEventsPattern;

    // ── Exchange ──────────────────────────────────────────────────────────────

    @Bean
    public TopicExchange platformEventsExchange() {
        return ExchangeBuilder.topicExchange(exchangeName)
                .durable(true)
                .build();
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(exchangeName + ".dlx")
                .durable(true)
                .build();
    }

    // ── Queues ────────────────────────────────────────────────────────────────

    /**
     * Email queue with DLQ routing so unprocessable messages are preserved.
     */
    @Bean
    public Queue emailNotificationsQueue() {
        return QueueBuilder.durable(emailQueue)
                .withArgument("x-dead-letter-exchange", exchangeName + ".dlx")
                .withArgument("x-dead-letter-routing-key", deadLetterQueue)
                .build();
    }

    @Bean
    public Queue webhookNotificationsQueue() {
        return QueueBuilder.durable(webhookQueue)
                .withArgument("x-dead-letter-exchange", exchangeName + ".dlx")
                .withArgument("x-dead-letter-routing-key", deadLetterQueue)
                .build();
    }

    @Bean
    public Queue deadLetterQueueBean() {
        return QueueBuilder.durable(deadLetterQueue).build();
    }

    // ── Bindings ─────────────────────────────────────────────────────────────

    @Bean
    public Binding emailQueueBinding() {
        return BindingBuilder.bind(emailNotificationsQueue())
                .to(platformEventsExchange())
                .with(allUserEventsPattern); // user.# catches all user events
    }

    @Bean
    public Binding webhookQueueBinding() {
        return BindingBuilder.bind(webhookNotificationsQueue())
                .to(platformEventsExchange())
                .with(allUserEventsPattern);
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueueBean())
                .to(deadLetterExchange())
                .with(deadLetterQueue);
    }

    // ── Messaging Infrastructure ──────────────────────────────────────────────

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(jsonMessageConverter());
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setConcurrentConsumers(2);
        factory.setMaxConcurrentConsumers(5);
        return factory;
    }
}
