package com.macro.mall.portal.flash;

import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import com.macro.mall.portal.service.OmsPortalOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;

@Slf4j
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mall.flash-sale.enabled", havingValue = "true")
class FlashSaleDelivery {
    static final String QUEUE = "mall.flash-sale.order";
    private final FlashReservationStore reservationStore;
    private final FlashSaleRepository repository;
    private final FlashOrderWriter writer;
    private final RabbitTemplate rabbit;
    private final OmsPortalOrderService orders;

    @Bean
    Queue flashSaleQueue() {
        return new Queue(QUEUE, true);
    }

    @Scheduled(fixedDelay = 1000)
    public void dispatch() {
        for (String id : reservationStore.due()) {
            try {
                rabbit.convertAndSend("", QUEUE, id, message -> {
                    message.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                    return message;
                });
            } catch (AmqpException exception) {
                log.warn("Flash sale publish failed for {}. The reservation remains queued for retry.", id);
            }
        }
    }

    @RabbitListener(queues = QUEUE)
    public void process(String id) {
        try {
            Request request = reservationStore.find(id);
            if (request == null) return;
            Result result = writer.create(request);
            if ("CREATED".equals(result.state())) {
                try {
                    orders.sendDelayMessageCancelOrder(result.orderId());
                } catch (RuntimeException exception) {
                    log.warn("Flash sale close message failed for order {}. The timeout scan will retry closing it.",
                            result.orderId());
                }
            }
            reservationStore.settle(result);
        } catch (RuntimeException exception) {
            log.warn("Flash sale processing failed for {}. The reservation will be delivered again.", id, exception);
            throw new AmqpRejectAndDontRequeueException("Flash sale outbox retains the request", exception);
        }
    }

    @Scheduled(fixedDelay = 5000)
    public void compensate() {
        for (Result result : repository.pendingCompensations()) {
            reservationStore.settle(result);
            repository.confirmCompensation(result.requestId());
        }
    }

    @Scheduled(fixedDelay = 30000)
    public void closeExpiredOrders() {
        for (Long orderId : repository.expiredOrders()) {
            try {
                orders.cancelOrder(orderId);
            } catch (RuntimeException exception) {
                log.warn("Flash sale timeout closing failed for order {}", orderId, exception);
            }
        }
    }
}
