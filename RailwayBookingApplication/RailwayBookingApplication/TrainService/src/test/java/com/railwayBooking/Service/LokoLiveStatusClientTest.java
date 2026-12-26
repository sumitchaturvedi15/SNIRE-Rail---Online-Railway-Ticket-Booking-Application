package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;

class LokoLiveStatusClientTest {

    private static final String IXIGO_RUNNING_JSON = """
            {
              "data": {
                "trainCode": "12002",
                "trainName": "Shatabdi Expres",
                "startDate": "10 Dec 2026",
                "departed": true,
                "terminated": false,
                "curStn": "JLN",
                "curStnName": "Jakhalaun",
                "totalLateMins": 9,
                "latitude": 24.4896,
                "longitude": 78.3263,
                "speed": 85,
                "distanceFromCurrentStation": 6.61,
                "lastUpdated": "10 Dec 2026 12:07",
                "stations": [
                  {
                    "stnCode": "NDLS",
                    "stnName": "New Delhi",
                    "schArrTime": "",
                    "schDepTime": "06:00",
                    "actArr": "",
                    "actDep": "06:07",
                    "delayArr": 0,
                    "delayDep": 7,
                    "distance": 0,
                    "pfNo": 1,
                    "haltMins": 0,
                    "stoppingStn": true,
                    "travelled": true
                  },
                  {
                    "stnCode": "JLN",
                    "stnName": "Jakhalaun",
                    "schArrTime": "11:58",
                    "schDepTime": "11:58",
                    "actArr": "12:07",
                    "actDep": "12:07",
                    "delayArr": 9,
                    "delayDep": 9,
                    "distance": 516,
                    "pfNo": 0,
                    "haltMins": 0,
                    "stoppingStn": false,
                    "travelled": true
                  },
                  {
                    "stnCode": "BINA",
                    "stnName": "Bina Jn",
                    "schArrTime": "12:40",
                    "schDepTime": "12:42",
                    "actArr": "12:49",
                    "actDep": "12:51",
                    "delayArr": 9,
                    "delayDep": 9,
                    "distance": 563,
                    "pfNo": 3,
                    "haltMins": 2,
                    "stoppingStn": true,
                    "travelled": false
                  },
                  {
                    "stnCode": "RKMP",
                    "stnName": "Rani Kamalapati",
                    "schArrTime": "14:40",
                    "schDepTime": "",
                    "actArr": "14:40",
                    "actDep": "",
                    "delayArr": 0,
                    "delayDep": 0,
                    "distance": 707,
                    "pfNo": 1,
                    "haltMins": 0,
                    "stoppingStn": true,
                    "travelled": false
                  }
                ]
              }
            }
            """;

    private static final String IXIGO_NOT_STARTED_JSON = """
            {
              "data": {
                "trainCode": "12627",
                "trainName": "",
                "startDate": "10 Dec 2026",
                "departed": false,
                "terminated": false,
                "curStn": "SBC",
                "curStnName": "Ksr Bengaluru",
                "totalLateMins": 0,
                "lastUpdated": "10 Dec 2026 10:00",
                "stations": [
                  {
                    "stnCode": "SBC",
                    "stnName": "Ksr Bengaluru",
                    "schArrTime": "",
                    "schDepTime": "19:20",
                    "actArr": "",
                    "actDep": "19:20",
                    "delayArr": 0,
                    "delayDep": 0,
                    "distance": 0,
                    "pfNo": 2,
                    "haltMins": 0,
                    "stoppingStn": true,
                    "travelled": false
                  },
                  {
                    "stnCode": "NDLS",
                    "stnName": "New Delhi",
                    "schArrTime": "09:00",
                    "schDepTime": "",
                    "actArr": "09:00",
                    "actDep": "",
                    "delayArr": 0,
                    "delayDep": 0,
                    "distance": 2368,
                    "pfNo": 4,
                    "haltMins": 0,
                    "stoppingStn": true,
                    "travelled": false
                  }
                ]
              }
            }
            """;

    private static final String WIMT_RUNNING_JSON = """
            {
              "train_name": "NDLS TEJAS RAJ",
              "source_station": "MMCT",
              "destination_station": "NDLS",
              "curStn": "ST",
              "lat": 21.17,
              "lng": 72.83,
              "lastUpdateIsoDate": "2026-12-10T12:10:00+05:30",
              "days_schedule": [
                {
                  "station_code": "MMCT",
                  "sch_arrival_time": "17:00",
                  "sch_departure_time": "17:00",
                  "actual_arrival_time": "17:00",
                  "actual_departure_time": "17:00",
                  "delay_in_arrival": 0,
                  "delay_in_departure": 0,
                  "platform": "1",
                  "distance": 0.0,
                  "stops": true,
                  "departed": true
                },
                {
                  "station_code": "ST",
                  "sch_arrival_time": "19:43",
                  "sch_departure_time": "19:48",
                  "actual_arrival_time": "19:55",
                  "actual_departure_time": "20:00",
                  "delay_in_arrival": 12,
                  "delay_in_departure": 12,
                  "platform": "1",
                  "distance": 263.1,
                  "stops": true,
                  "departed": true
                },
                {
                  "station_code": "NDLS",
                  "sch_arrival_time": "08:32",
                  "sch_departure_time": "08:32",
                  "actual_arrival_time": "08:32",
                  "actual_departure_time": "08:32",
                  "delay_in_arrival": 0,
                  "delay_in_departure": 0,
                  "platform": "3",
                  "distance": 1384.4,
                  "stops": true,
                  "departed": false
                }
              ]
            }
            """;

    @Test
    @DisplayName("Should parse Loko ixigo live status response and cache repeated requests")
    void testIxigoLiveStatusAndCaching() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://lokox.devh.in");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LokoLiveStatusClient client = new LokoLiveStatusClient(
                builder.build(), new StationCatalogService(), true, "ixigo", 60);

        server.expect(once(), requestTo("https://lokox.devh.in/api/v1/train/live/status"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(IXIGO_RUNNING_JSON, MediaType.APPLICATION_JSON));

        LocalDate date = LocalDate.of(2026, 12, 10);
        Optional<TrainStatusDTO> first = client.fetchLiveStatus("12002", date, null);
        Optional<TrainStatusDTO> second = client.fetchLiveStatus("12002", date, null);

        server.verify();
        assertTrue(first.isPresent());
        assertTrue(second.isPresent());

        TrainStatusDTO dto = first.get();
        assertEquals("12002", dto.getTrainNumber());
        assertEquals("Shatabdi Expres", dto.getTrainName());
        assertEquals("SHATABDI", dto.getTrainType());
        assertEquals("DELAYED", dto.getStatus());
        assertEquals(9, dto.getDelayMinutes());
        assertEquals("Jakhalaun", dto.getCurrentStation());
        assertEquals("JLN", dto.getCurrentStationCode());
        assertEquals("Bina Jn", dto.getNextStation());
        assertEquals("BINA", dto.getNextStationCode());
        assertEquals(3, dto.getPlatformNumber());
        assertEquals(73, dto.getPercentageComplete());
        assertEquals("LOKO_IXIGO", dto.getDataSource());
        assertEquals(85, dto.getSpeedKmph());
        assertEquals(4, dto.getStops().size());
        assertEquals("PASSED", dto.getStops().get(0).getStopStatus());
        assertEquals("CURRENT", dto.getStops().get(1).getStopStatus());
        assertFalse(dto.getStops().get(1).isStoppingStation());
        assertEquals("UPCOMING", dto.getStops().get(2).getStopStatus());
    }

    @Test
    @DisplayName("Should fall back to WIMT provider when ixigo fails")
    void testWimtFallbackWhenIxigoFails() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://lokox.devh.in");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LokoLiveStatusClient client = new LokoLiveStatusClient(
                builder.build(), new StationCatalogService(), true, "ixigo", 60);

        server.expect(once(), requestTo("https://lokox.devh.in/api/v1/train/live/status"))
                .andRespond(withServerError());
        server.expect(once(), requestTo("https://lokox.devh.in/api/v1/train/live/status"))
                .andRespond(withSuccess(WIMT_RUNNING_JSON, MediaType.APPLICATION_JSON));

        Optional<TrainStatusDTO> result = client.fetchLiveStatus("12951", LocalDate.of(2026, 12, 10), null);

        server.verify();
        assertTrue(result.isPresent());
        TrainStatusDTO dto = result.get();
        assertEquals("LOKO_WIMT", dto.getDataSource());
        assertEquals("Surat", dto.getCurrentStation());
        assertEquals("ST", dto.getCurrentStationCode());
        assertEquals("New Delhi", dto.getNextStation());
        assertEquals("DELAYED", dto.getStatus());
        assertEquals(12, dto.getDelayMinutes());
    }

    @Test
    @DisplayName("Should auto-select yesterday's active run when today's instance has not departed yet")
    void testAutoDatePrefersYesterdayActiveOverTodayNotStarted() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://lokox.devh.in");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        LokoLiveStatusClient client = new LokoLiveStatusClient(
                builder.build(), new StationCatalogService(), true, "ixigo", 60);

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        // First call checks today -> NOT_STARTED
        server.expect(once(), requestTo("https://lokox.devh.in/api/v1/train/live/status"))
                .andRespond(withSuccess(IXIGO_NOT_STARTED_JSON, MediaType.APPLICATION_JSON));
        // Second call checks yesterday -> actively DELAYED
        server.expect(once(), requestTo("https://lokox.devh.in/api/v1/train/live/status"))
                .andRespond(withSuccess(IXIGO_RUNNING_JSON.replace("\"12002\"", "\"12627\""), MediaType.APPLICATION_JSON));

        Train local = new Train();
        local.setTrainNumber("12627");
        local.setTrainName("Karnataka Express");
        local.setTrainType("SUPERFAST");

        Optional<TrainStatusDTO> result = client.fetchLiveStatus("12627", null, local);

        server.verify();
        assertTrue(result.isPresent());
        assertEquals("DELAYED", result.get().getStatus());
        assertEquals(today.minusDays(1).toString(), result.get().getJourneyDate());
        assertEquals("SUPERFAST", result.get().getTrainType());
    }
}
