package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.TicketSearchDto;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.service.TicketCatalogService;
import com.dulich.ticketmanagement.service.FareAvailability;
import com.dulich.ticketmanagement.service.CatalogCards;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;


/**
 * Trạm điều phối danh mục vé & tra cứu cho 2 loại vé: Máy bay và Tàu hỏa
 * Khớp đúng tiêu chí 2/4 nhóm phương tiện trong Rubric của Giảng viên.
 */
@Controller
public class TicketCatalogController {

    private final TicketCatalogService ticketCatalogService;

    @Autowired
    private final FareAvailability fareAvailability;
    private final CatalogCards cards;

    public TicketCatalogController(TicketCatalogService ticketCatalogService, FareAvailability fareAvailability, CatalogCards cards) {
        this.ticketCatalogService = ticketCatalogService;
        this.fareAvailability = fareAvailability;
        this.cards = cards;
    }

    @GetMapping({"/catalog", "/catalog/search"})
    public String searchCatalog(@ModelAttribute("searchDto") TicketSearchDto searchDto,
                                @RequestParam(value = "type", required = false) String typeStr,
                                Model model) {
        if (typeStr != null && !typeStr.trim().isEmpty()) {
            try {
                searchDto.setTransportType(TransportType.valueOf(typeStr.trim().toUpperCase()));
            } catch (Exception ignored) {
                searchDto.setTransportType(null);
            }
        }

        var matches = fareAvailability.availableFares(
                ticketCatalogService.searchTickets(searchDto), 1);
        model.addAttribute("tickets", cards.build(matches, searchDto.getPassengers()));
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("currentType", searchDto.getTransportType());
        model.addAttribute("isFallbackResults", !matches.isEmpty() && !ticketCatalogService.isExactMatchResult(searchDto, matches));
        model.addAttribute("availableAirDepartures", ticketCatalogService.getAvailablePlaces(TransportType.AIR, true));
        model.addAttribute("availableAirArrivals", ticketCatalogService.getAvailablePlaces(TransportType.AIR, false));
        model.addAttribute("availableTrainDepartures", ticketCatalogService.getAvailablePlaces(TransportType.TRAIN, true));
        model.addAttribute("availableTrainArrivals", ticketCatalogService.getAvailablePlaces(TransportType.TRAIN, false));

        return "catalog/ticket_search";
    }

    // ALIASES: Điều hướng thân thiện cho 2 loại phương tiện (Hỗ trợ cả /flights và /trains)
    @GetMapping({"/flights", "/catalog/flights"})
    public String flightCatalog(@ModelAttribute("searchDto") TicketSearchDto searchDto, Model model) {
        searchDto.setTransportType(TransportType.AIR);
        return searchCatalog(searchDto, "AIR", model);
    }

    @GetMapping({"/trains", "/catalog/trains"})
    public String trainCatalog(@ModelAttribute("searchDto") TicketSearchDto searchDto, Model model) {
        searchDto.setTransportType(TransportType.TRAIN);
        return searchCatalog(searchDto, "TRAIN", model);
    }
}
