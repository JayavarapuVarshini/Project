package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.model.Restaurant;
import soa.repository.RestaurantRepository;

/** Unit tests for RestaurantService with a mocked repository (JUnit 5 + Mockito + AssertJ). */
class RestaurantServiceTest {

    private RestaurantRepository repository;
    private RestaurantService service;

    @BeforeEach
    void setUp() {
        repository = mock(RestaurantRepository.class);
        service = new RestaurantService(repository);
    }

    private static Restaurant restaurant(Long id, String name, String location) {
        Restaurant r = new Restaurant();
        r.setId(id);
        r.setName(name);
        r.setLocation(location);
        return r;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("Positive: get all restaurants")
    void getAll() {
        when(repository.findAll()).thenReturn(List.of(restaurant(1L, "A2B", "Chennai")));

        Map<String, Object> response = map(service.getAllRestaurants());

        assertThat(response).containsEntry("code", 200);
        assertThat((List<?>) response.get("restaurants")).hasSize(1);
    }

    @Test
    @DisplayName("Positive: add restaurant")
    void add() {
        when(repository.save(any(Restaurant.class))).thenAnswer(inv -> {
            Restaurant r = inv.getArgument(0);
            r.setId(5L);
            return r;
        });

        Map<String, Object> response = map(service.addRestaurant(restaurant(null, "Paradise", "Hyderabad")));

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("message", "Restaurant added successfully");
        assertThat(((Restaurant) response.get("restaurant")).getId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("Positive: update existing restaurant")
    void updateExisting() {
        when(repository.existsById(1L)).thenReturn(true);
        when(repository.save(any(Restaurant.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, Object> response = map(service.updateRestaurant(1L, restaurant(null, "New", "Delhi")));

        assertThat(response).containsEntry("code", 200);
        assertThat(((Restaurant) response.get("restaurant")).getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Negative: update missing restaurant -> code 404, nothing saved")
    void updateMissing() {
        when(repository.existsById(99L)).thenReturn(false);

        Map<String, Object> response = map(service.updateRestaurant(99L, restaurant(null, "X", "Y")));

        assertThat(response).containsEntry("code", 404).containsEntry("message", "Restaurant not found");
        verify(repository, never()).save(any(Restaurant.class));
    }

    @Test
    @DisplayName("Positive / Negative: delete existing and missing restaurant")
    void delete() {
        when(repository.existsById(1L)).thenReturn(true);
        when(repository.existsById(2L)).thenReturn(false);

        assertThat(map(service.deleteRestaurant(1L))).containsEntry("code", 200);
        assertThat(map(service.deleteRestaurant(2L))).containsEntry("code", 404);
        verify(repository).deleteById(1L);
        verify(repository, never()).deleteById(2L);
    }

    @Test
    @DisplayName("Negative: database error -> code 500 with message")
    void databaseError() {
        when(repository.findAll()).thenThrow(new RuntimeException("DB down"));

        assertThat(map(service.getAllRestaurants()))
                .containsEntry("code", 500)
                .containsEntry("message", "DB down");
    }
}
