package com.hiroki.flight_manager;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReferenceDataApiTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM additional_item WHERE description = ?", "Hidden Add-on Test");
    }

    @Test
    void citiesArePublicPagedAndSorted() throws Exception {
        mockMvc.perform(get("/api/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].id").value("a0000000-0000-0000-0000-000000000001"))
                .andExpect(jsonPath("$.content[0].name").value("Manila"))
                .andExpect(jsonPath("$.content[0].country").value("PH"))
                .andExpect(jsonPath("$.content[0].timezone").value("Asia/Manila"))
                .andExpect(jsonPath("$.content[1].name").value("Singapore"));

        mockMvc.perform(get("/api/cities").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void flightsArePublicAndSortedByFlightNumber() throws Exception {
        mockMvc.perform(get("/api/flights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].flightNumber").value("MA 800"))
                .andExpect(jsonPath("$.content[0].originCityId").value("a0000000-0000-0000-0000-000000000001"))
                .andExpect(jsonPath("$.content[0].destinationCityId").value("a0000000-0000-0000-0000-000000000002"))
                .andExpect(jsonPath("$.content[1].flightNumber").value("MA 801"));
    }

    @Test
    void cabinClassesArePublicAndSortedByName() throws Exception {
        mockMvc.perform(get("/api/cabin-classes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].name").value("BUSINESS"))
                .andExpect(jsonPath("$.content[1].name").value("ECONOMY"));
    }

    @Test
    void additionalItemsReturnOnlyActiveSortedByDescription() throws Exception {
        jdbc.update(
                "INSERT INTO additional_item (description, unit_price, is_active) VALUES (?, ?, ?)",
                "Hidden Add-on Test", 99.00, false);

        mockMvc.perform(get("/api/additional-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].description").value("Additional baggage allowance (5 kg)"))
                .andExpect(jsonPath("$.content[0].unitPrice").value(237.00))
                .andExpect(jsonPath("$.content[0].isActive").doesNotExist())
                .andExpect(jsonPath("$.content[1].description").value("Terminal Fees"))
                .andExpect(jsonPath("$.content[1].unitPrice").value(273.00))
                .andExpect(jsonPath("$.content[2].description").value("Travel Insurance"))
                .andExpect(jsonPath("$.content[2].unitPrice").value(208.00));
    }
}
