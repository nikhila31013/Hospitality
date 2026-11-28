
package com.grandvista.bookingservice;

import java.time.temporal.ChronoUnit;
import java.time.LocalDate;
import java.util.*;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingRepository repo;
    private final RestClient http = RestClient.create();

    public BookingController(BookingRepository r) {
        repo = r;
    }

    record CreateBooking(
            Long roomId,
            String guestName,
            LocalDate checkIn,
            LocalDate checkOut) {
    }

    record RoomDto(
            Long id,
            String propertyName,
            String roomType,
            int capacity,
            double pricePerNight,
            boolean active,
            boolean available) {
    }

    @GetMapping
    public List<Booking> all() {
        return repo.findAll();
    }

    @GetMapping("/{id}")
    public Booking one(@PathVariable("id") Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Booking not found"));
    }

    @PostMapping
    public synchronized ResponseEntity<?> create(
            @RequestBody CreateBooking req) {

        if (req.roomId() == null ||
                req.guestName() == null ||
                req.guestName().isBlank() ||
                req.checkIn() == null ||
                req.checkOut() == null ||
                !req.checkOut().isAfter(req.checkIn())) {

            return ResponseEntity.badRequest()
                    .body(Map.of("error",
                            "Valid roomId, guestName, checkIn and checkOut are required"));
        }

        RoomDto room;

        try {
            room = http.get()
                    .uri("http://localhost:8082/api/rooms/{id}", req.roomId())
                    .retrieve()
                    .body(RoomDto.class);

        } catch (Exception e) {
            return ResponseEntity.status(503)
                    .body(Map.of("error",
                            "Room service unavailable or room not found"));
        }

        if (room == null || !room.active() || !room.available()) {
            return ResponseEntity.status(409)
                    .body(Map.of("error", "Room is not available"));
        }

        for (Booking b : repo.findByRoomIdAndStatusIn(
                req.roomId(),
                List.of("PENDING_PAYMENT", "CONFIRMED"))) {

            if (req.checkIn().isBefore(b.checkOut) &&
                    req.checkOut().isAfter(b.checkIn)) {

                return ResponseEntity.status(409)
                        .body(Map.of("error",
                                "Reservation collision: room is already booked for these dates"));
            }
        }

        Booking b = new Booking();

        b.roomId = req.roomId();
        b.guestName = req.guestName();
        b.checkIn = req.checkIn();
        b.checkOut = req.checkOut();

        b.totalAmount = room.pricePerNight()
                * ChronoUnit.DAYS.between(req.checkIn(), req.checkOut());

        return ResponseEntity.status(201).body(repo.save(b));
    }

    @PostMapping("/{id}/pay")
    public synchronized ResponseEntity<?> pay(
            @PathVariable("id") Long id,
            @RequestParam(value = "method", defaultValue = "CARD_DEMO") String method) {

        Booking b = one(id);

        if (!"PENDING_PAYMENT".equals(b.status)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Booking is not awaiting payment"));
        }

        try {

            Map result = http.post()
                    .uri("http://localhost:8084/api/payments")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "bookingId", b.id,
                            "amount", b.totalAmount,
                            "method", method))
                    .retrieve()
                    .body(Map.class);

            b.status = "CONFIRMED";
            repo.save(b);

            return ResponseEntity.ok(
                    Map.of("booking", b, "payment", result));

        } catch (Exception e) {

            return ResponseEntity.status(502)
                    .body(Map.of("error",
                            "Payment failed; booking remains pending"));
        }
    }

    @DeleteMapping("/{id}")
    public Booking cancel(@PathVariable("id") Long id) {

        Booking b = one(id);
        b.status = "CANCELLED";

        return repo.save(b);
    }
}
