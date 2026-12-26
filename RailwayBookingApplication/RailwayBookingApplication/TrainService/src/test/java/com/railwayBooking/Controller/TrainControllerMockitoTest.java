package com.railwayBooking.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;
import com.railwayBooking.Service.TrainService;

@ExtendWith(MockitoExtension.class)
class TrainControllerMockitoTest {

    @Mock
    private TrainService trainService;

    @InjectMocks
    private TrainController trainController;

    @Test
    @DisplayName("Should search, fetch status, and manage trains through mocked TrainService")
    void testTrainControllerWithMockito() {
        Train t = new Train();
        t.setTrainNumber("12951");
        t.setTrainName("Mumbai Rajdhani");
        t.setSource("New Delhi");
        t.setDestination("Mumbai Central");
        t.setAvailableClasses("SL,3A,2A,1A");

        TrainStatusDTO status = new TrainStatusDTO();
        status.setTrainNumber("12951");
        status.setStatus("ON_TIME");

        when(trainService.searchTrain("New Delhi", "Mumbai Central")).thenReturn(List.of(t));
        when(trainService.getTrainByNumber("12951")).thenReturn(t);
        when(trainService.getLiveStatus("12951")).thenReturn(status);
        when(trainService.addTrain(any(Train.class))).thenReturn(t);

        assertEquals(1, trainController.searchTrain("New Delhi", "Mumbai Central").size());
        assertEquals("12951", trainController.getTrain("12951").getTrainNumber());
        assertEquals("ON_TIME", trainController.getTrainStatus("12951").getStatus());
        assertEquals(4, trainController.getAvailableClasses("12951").length);
        assertEquals("Mumbai Rajdhani", trainController.addTrain(t).getTrainName());

        verify(trainService, times(1)).searchTrain("New Delhi", "Mumbai Central");
        verify(trainService, times(1)).getLiveStatus("12951");
    }
}
