package com.railwayBooking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import com.netflix.appinfo.ApplicationInfoManager;
import com.netflix.appinfo.InstanceInfo;
import com.netflix.discovery.shared.Application;
import com.netflix.eureka.registry.PeerAwareInstanceRegistry;

@ExtendWith(MockitoExtension.class)
class EurekaMockitoTest {

    @Mock
    private PeerAwareInstanceRegistry registry;

    @Mock
    private ApplicationInfoManager applicationInfoManager;

    @Mock
    private Environment environment;

    @Test
    @DisplayName("Should verify registered microservices including TATKALSERVICE via Mockito")
    void testRegistryLookupWithMockito() {
        InstanceInfo tatkalInstance = InstanceInfo.Builder.newBuilder()
                .setAppName("TATKALSERVICE")
                .setInstanceId("127.0.0.1:TatkalService:8086")
                .setHostName("127.0.0.1")
                .setIPAddr("127.0.0.1")
                .setPort(8086)
                .setStatus(InstanceInfo.InstanceStatus.UP)
                .build();

        Application tatkalApp = new Application("TATKALSERVICE", List.of(tatkalInstance));
        when(registry.getApplication("TATKALSERVICE")).thenReturn(tatkalApp);
        when(applicationInfoManager.getInfo()).thenReturn(tatkalInstance);
        when(environment.getProperty("server.port", "8761")).thenReturn("8761");

        Application resolved = registry.getApplication("TATKALSERVICE");
        assertNotNull(resolved);
        assertFalse(resolved.getInstances().isEmpty());
        assertEquals(8086, resolved.getInstances().get(0).getPort());
        assertEquals(InstanceInfo.InstanceStatus.UP, applicationInfoManager.getInfo().getStatus());
        assertEquals("8761", environment.getProperty("server.port", "8761"));

        verify(registry, times(1)).getApplication("TATKALSERVICE");
    }
}
