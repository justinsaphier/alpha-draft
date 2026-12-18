package com.alphadraft.skeleton.research;

import com.alphadraft.skeleton.league.LeagueException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Problems on the stock research endpoints become { "message": ... } with the right status.
@RestControllerAdvice(assignableTypes = {StockResearchController.class, LeagueStockController.class,
        AdminBlurbController.class})
public class ResearchErrorHandler {

    @ExceptionHandler(ResearchException.class)
    public ResponseEntity<Map<String, String>> handle(ResearchException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(LeagueException.class)
    public ResponseEntity<Map<String, String>> handle(LeagueException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handle(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("message", "The request could not be read."));
    }
}
