package com.kettik.controller;

import com.kettik.dto.TourDetailsResponse;
import com.kettik.dto.AddDatesRequest;
import com.kettik.dto.AdminTourResponse;
import com.kettik.dto.CapacityRequest;
import com.kettik.dto.CreateTourRequest;
import com.kettik.dto.CreateTripDateRequest;
import com.kettik.dto.ScheduleRequest;
import com.kettik.dto.ScheduleResult;
import com.kettik.service.AdminTourService;
import com.kettik.service.TourService;
import com.kettik.service.TripReminderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/** Админка туров. Доступна только роли ADMIN (см. SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminTourService adminTourService;
    private final TripReminderService reminderService;
    private final TourService tourService;

    public AdminController(AdminTourService adminTourService, TripReminderService reminderService, TourService tourService) {
        this.adminTourService = adminTourService;
        this.reminderService = reminderService;
        this.tourService = tourService;
    }

    /**
     * POST /api/admin/reminders/run — отправить напоминания «завтра выезд» прямо сейчас, не дожидаясь 19:00.
     * Удобно для проверки. Повторно тем же клиентам не отправит. В ответе — сколько отправили.
     */
    @PostMapping("/reminders/run")
    public Map<String, Integer> runReminders() {
        return Map.of("sent", reminderService.sendTomorrowReminders());
    }

    // ---------- Туры ----------

    /** GET /api/admin/tours — все туры, включая черновики. */
    @GetMapping("/tours")
    public List<AdminTourResponse> list() {
        return adminTourService.list();
    }

    @GetMapping("/tours/{id}")
    public AdminTourResponse get(@PathVariable Long id) {
        return adminTourService.get(id);
    }

    /** POST /api/admin/tours — новый тур (создаётся черновиком). */
    @PostMapping("/tours")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminTourResponse create(@Valid @RequestBody CreateTourRequest request) {
        return adminTourService.create(request);
    }

    /** PUT /api/admin/tours/5 — изменить тур. */
    @PutMapping("/tours/{id}")
    public AdminTourResponse update(@PathVariable Long id, @Valid @RequestBody CreateTourRequest request) {
        return adminTourService.update(id, request);
    }

    @PostMapping("/tours/{id}/publish")
    public AdminTourResponse publish(@PathVariable Long id) {
        return adminTourService.publish(id);
    }

    @PostMapping("/tours/{id}/unpublish")
    public AdminTourResponse unpublish(@PathVariable Long id) {
        return adminTourService.unpublish(id);
    }

    /** DELETE /api/admin/tours/5 — удалить тур без броней. */
    @DeleteMapping("/tours/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        adminTourService.delete(id);
    }

    // ---------- Даты ----------

    @PostMapping("/tours/{id}/dates")
    public AdminTourResponse addDate(@PathVariable Long id, @Valid @RequestBody CreateTripDateRequest request) {
        return adminTourService.addDate(id, request);
    }

    /** POST /api/admin/tours/5/dates/batch – добавить несколько отдельных дат сразу ({"dates": [...], "capacity": 18}). */
    @PostMapping("/tours/{id}/dates/batch")
    public ScheduleResult addDates(@PathVariable Long id, @Valid @RequestBody AddDatesRequest request) {
        return adminTourService.addDates(id, request);
    }

    /** POST /api/admin/tours/5/schedule — создать выезды по дням недели. */
    @PostMapping("/tours/{id}/schedule")
    public ScheduleResult addSchedule(@PathVariable Long id, @Valid @RequestBody ScheduleRequest request) {
        return adminTourService.addSchedule(id, request);
    }

    @PatchMapping("/dates/{id}")
    public AdminTourResponse changeCapacity(@PathVariable Long id, @Valid @RequestBody CapacityRequest request) {
        return adminTourService.changeCapacity(id, request.capacity());
    }

    @DeleteMapping("/dates/{id}")
    public AdminTourResponse deleteDate(@PathVariable Long id) {
        return adminTourService.deleteDate(id);
    }

    // ---------- Фото ----------

    /** POST /api/admin/tours/5/photos — загрузить фото (multipart, поле files). */
    @PostMapping(value = "/tours/{id}/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AdminTourResponse addPhotos(@PathVariable Long id, @RequestParam("files") List<MultipartFile> files) {
        return adminTourService.addPhotos(id, files);
    }

    @DeleteMapping("/tours/{id}/photos/{name}")
    public AdminTourResponse deletePhoto(@PathVariable Long id, @PathVariable String name) {
        return adminTourService.deletePhoto(id, name);
    }

    /** POST /api/admin/tours/5/photos/имя/cover — сделать фото обложкой. */
    @PostMapping("/tours/{id}/photos/{name}/cover")
    public AdminTourResponse makeCover(@PathVariable Long id, @PathVariable String name) {
        return adminTourService.makeCover(id, name);
    }

    /** GET /api/admin/tours/5/preview – как тур будет выглядеть на сайте (работает и для черновика). */
    @GetMapping("/tours/{id}/preview")
    public TourDetailsResponse preview(@PathVariable Long id) {
        return tourService.preview(id);
    }

    /** POST /api/admin/tours/5/program-pdf – прикрепить PDF с программой (multipart, поле file). Старый заменяется. */
    @PostMapping(value = "/tours/{id}/program-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AdminTourResponse uploadProgramPdf(@PathVariable Long id, @RequestParam("file") MultipartFile file) {
        return adminTourService.uploadProgramPdf(id, file);
    }

    @DeleteMapping("/tours/{id}/program-pdf")
    public AdminTourResponse deleteProgramPdf(@PathVariable Long id) {
        return adminTourService.deleteProgramPdf(id);
    }
}
