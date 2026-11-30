package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.service.AppointmentService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.ui.ConcurrentModel;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AppointmentControllerTest {

    @Test
    void onlyInternalStaffCanListStandaloneConsultations() {
        AppointmentService service = mock(AppointmentService.class);
        AppointmentController controller = new AppointmentController(service, mock(UserRepository.class));
        String phone = "0901234567";

        ConcurrentModel agentModel = new ConcurrentModel();
        controller.listAppointments(phone, authentication("ROLE_AGENT"), agentModel);
        assertTrue(agentModel.containsAttribute("appointments"));
        assertFalse(agentModel.containsAttribute("standaloneAppointments"));
        verify(service, never()).findStandalone(phone);

        ConcurrentModel operatorModel = new ConcurrentModel();
        controller.listAppointments(phone, authentication("ROLE_OPERATOR"), operatorModel);
        assertTrue(operatorModel.containsAttribute("standaloneAppointments"));
        verify(service).findStandalone(phone);
    }

    private UsernamePasswordAuthenticationToken authentication(String role) {
        return UsernamePasswordAuthenticationToken.authenticated("staff", "", List.of(new SimpleGrantedAuthority(role)));
    }
}
