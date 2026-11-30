package com.furniture.orders.outbox;

import com.furniture.orders.entity.OutboxEvent;
import com.furniture.orders.outbox.domain.OutboxStatus;
import com.furniture.orders.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@RequiredArgsConstructor
@Component
public class OutboxPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String,String> kafkaTemplate;

    public List<OutboxEvent> findAllUnPublishedEvents(OutboxStatus outboxStatus) {
        return outboxEventRepository.findAllByStatus(outboxStatus);
    }

    @Scheduled(fixedRate = 50000)
    public void publishPendingEvents(){
        List <OutboxEvent> events = findAllUnPublishedEvents(OutboxStatus.PENDING);
        for (OutboxEvent event : events) {
            try {
                ProducerRecord<String,String> producerRecord
                        = new ProducerRecord<>("order-created"
                        ,event.getAggregateId().toString()
                        , event.getPayload());

                producerRecord.headers().add("eventId"
                        ,event.getEventId().toString().getBytes(StandardCharsets.UTF_8));

                CompletableFuture<SendResult<String,String>> future =
                        kafkaTemplate.send(producerRecord);
                SendResult<String, String> sendResult = future.get(10, TimeUnit.SECONDS);

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (ExecutionException | TimeoutException
                    |org.springframework.kafka.KafkaException
                    |org.apache.kafka.common.KafkaException e) {

                event.setRetryCount(event.getRetryCount()+1);

                log.error("Error publishing event to kafka for eventId={},aggregateId={},retryCount={}"
                        ,event.getEventId()
                        ,event.getAggregateId()
                        ,event.getRetryCount(),e);
                try{
                    outboxEventRepository.save(event);
                }catch(DataAccessException ex){
                    log.error("Failed to update retryCounter in DB for eventId={},aggregateId={}"
                    ,event.getEventId()
                    ,event.getAggregateId()
                    ,ex);
                }

                continue;
            }try{
                event.setPublishedAt(Instant.now());
                event.setStatus(OutboxStatus.PUBLISHED);
                outboxEventRepository.save(event);
            }catch (DataAccessException e){
                // TODO: Log database update failure
                // optional continue because there are no more statements outside the catch to execute;
                log.error("Kafka publishing succeeded but outbox status update failed for " +
                                "eventId={},aggregateId={}"
                        ,event.getEventId()
                        ,event.getAggregateId(),e);
            }

        }
    }
}
