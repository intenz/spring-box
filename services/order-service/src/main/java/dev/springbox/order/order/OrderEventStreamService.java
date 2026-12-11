package dev.springbox.order.order;

import dev.springbox.order.order.OrderService.OrderResponse;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class OrderEventStreamService {

    private static final Logger log = LoggerFactory.getLogger(OrderEventStreamService.class);
    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emittersByBuyer =
            new ConcurrentHashMap<>();

    public SseEmitter subscribe(String buyerSub) {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> emitters =
                emittersByBuyer.computeIfAbsent(buyerSub, ignored -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        Runnable cleanup = () -> removeEmitter(buyerSub, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        return emitter;
    }

    public void publishOrderUpdate(OrderResponse order) {
        List<SseEmitter> emitters = emittersByBuyer.get(order.buyerSub());
        if (emitters == null || emitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(
                        SseEmitter.event()
                                .name("order-updated")
                                .data(order, MediaType.APPLICATION_JSON)
                );
            } catch (IOException | IllegalStateException ex) {
                log.debug("Removing dead SSE emitter for buyer {}: {}", order.buyerSub(), ex.getMessage());
                removeEmitter(order.buyerSub(), emitter);
            }
        }
    }

    private void removeEmitter(String buyerSub, SseEmitter emitter) {
        emittersByBuyer.computeIfPresent(buyerSub, (key, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }
}
