package com.grandvista.roomservice;

import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.util.*;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {
	private final RoomRepository repo;

	public RoomController(RoomRepository r) {
		repo = r;
	}

	@GetMapping
	public List<Room> all() {
		return repo.findAll();
	}

	@GetMapping("/{id}")
	public Room one(@PathVariable Long id) {
		return repo.findById(id).orElseThrow(() -> new NoSuchElementException("Room not found"));
	}

	@PostMapping
	public ResponseEntity<Room> create(@RequestBody Room r) {
		if (r.pricePerNight < 0 || r.capacity < 1)
			return ResponseEntity.badRequest().build();
		return ResponseEntity.status(201).body(repo.save(r));
	}

	@PutMapping("/{id}/price")
	public Room price(@PathVariable Long id, @RequestParam double amount) {
		if (amount < 0)
			throw new IllegalArgumentException("price must be >= 0");
		Room r = one(id);
		r.pricePerNight = amount;
		return repo.save(r);
	}

	@PutMapping("/{id}/availability")
	public Room availability(@PathVariable Long id, @RequestParam boolean available) {
		Room r = one(id);
		r.available = available;
		return repo.save(r);
	}

	@GetMapping("/health")
	public Map<String, String> health() {
		return Map.of("status", "UP");
	}
}