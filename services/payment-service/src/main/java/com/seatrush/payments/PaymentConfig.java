package com.seatrush.payments;

import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
@EnableConfigurationProperties(PaymentConfig.Settings.class)
class PaymentConfig {

    @ConfigurationProperties("seatrush.payments")
    record Settings(String stripeSecretKey, String stripeWebhookSecret, String returnUrl) {}

    @Bean
    PaymentProvider paymentProvider(Settings settings) {
        PaymentProvider provider = StringUtils.hasText(settings.stripeSecretKey())
                ? new StripeProvider(settings.stripeSecretKey(), settings.returnUrl()) : new SimulatedProvider();
        LoggerFactory.getLogger(PaymentConfig.class).info("Payment provider: {}", provider.name());
        return provider;
    }
}
