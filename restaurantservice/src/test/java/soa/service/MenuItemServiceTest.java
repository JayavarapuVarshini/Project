package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.model.MenuItem;
import soa.repository.MenuItemRepository;

class MenuItemServiceTest {

    private final MenuItemRepository repository = mock(MenuItemRepository.class);
    private final MenuItemService service = new MenuItemService(repository);

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("Positive: add and list menu items")
    void addAndList() {
        MenuItem item = new MenuItem();
        item.setName("Dosa");
        item.setPrice(80);
        item.setRestaurantId(1L);
        item.setAvailable(true);
        when(repository.save(any(MenuItem.class))).thenReturn(item);
        when(repository.findAll()).thenReturn(List.of(item));

        assertThat(map(service.addMenuItem(item))).containsEntry("code", 200).containsEntry("menuItem", item);
        @SuppressWarnings("unchecked")
        List<MenuItem> menuItems = (List<MenuItem>) map(service.getAllMenuItems()).get("menuItems");
        assertThat(menuItems).containsExactly(item);
    }

    @Test
    @DisplayName("Negative: save fails -> code 500")
    void saveFails() {
        when(repository.save(any(MenuItem.class))).thenThrow(new RuntimeException("constraint"));

        assertThat(map(service.addMenuItem(new MenuItem()))).containsEntry("code", 500);
    }
}