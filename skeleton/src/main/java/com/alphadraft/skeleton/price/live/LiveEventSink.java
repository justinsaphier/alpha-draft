package com.alphadraft.skeleton.price.live;

import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

// Where a stream's events go. The real one writes Server-Sent Events; tests record them.
public interface LiveEventSink {

    // event: <name>, data: <JSON of data>
    void send(String name, Object data) throws IOException;

    // A comment line (": text"), which keeps proxies from closing a quiet connection.
    void comment(String text) throws IOException;

    void complete();

    static LiveEventSink of(SseEmitter emitter) {
        return new LiveEventSink() {
            @Override
            public void send(String name, Object data) throws IOException {
                emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
            }

            @Override
            public void comment(String text) throws IOException {
                emitter.send(SseEmitter.event().comment(text));
            }

            @Override
            public void complete() {
                emitter.complete();
            }
        };
    }
}
