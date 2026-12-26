package com.railwayBooking;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@ExtendWith(MockitoExtension.class)
class TatkalServiceApplicationTests {

    @Test
    void applicationClassLoads() {
        assertDoesNotThrow(TatkalServiceApplication::new);
    }
}
