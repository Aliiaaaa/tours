package com.kettik.service;

import com.kettik.dto.AddDatesRequest;
import com.kettik.dto.AdminTourResponse;
import com.kettik.dto.AdminTripDateResponse;
import com.kettik.dto.CreateTourRequest;
import com.kettik.dto.CreateTripDateRequest;
import com.kettik.dto.PhotoResponse;
import com.kettik.dto.ScheduleRequest;
import com.kettik.dto.ScheduleResult;
import com.kettik.entity.BookingStatus;
import com.kettik.entity.Organizer;
import com.kettik.entity.Tour;
import com.kettik.entity.TripDate;
import com.kettik.exception.BookingException;
import com.kettik.exception.NotFoundException;
import com.kettik.repository.BookingEventRepository;
import com.kettik.repository.BookingRepository;
import com.kettik.repository.OrganizerRepository;
import com.kettik.repository.TourRepository;
import com.kettik.repository.TripDateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.EnumSet;

/**
 * Админка туров: создание, редактирование, черновик/публикация, даты, расписание и фото.
 *
 * Правила:
 *  - новый тур — черновик, клиенты его не видят, пока админ не опубликует;
 *  - тур с бронями удалить нельзя (потеряется история) — только скрыть;
 *  - дату с бронями удалить нельзя — только отменить выезд (тогда клиентам предложат перенос или возврат);
 *  - мест на дате нельзя сделать меньше, чем уже забронировано.
 */
@Service
@Transactional(readOnly = true)
public class AdminTourService {

    /** Брони, которые не мешают удалить тур или дату: отменённые и просроченные (если по ним не платили). */
    static final Set<BookingStatus> FREE_TO_DELETE = EnumSet.of(BookingStatus.CANCELLED, BookingStatus.EXPIRED);

    static final int MAX_SCHEDULE_DAYS = 366; // расписание — максимум на год за раз (защита от случайных тысяч дат)

    private final TourRepository tourRepository;
    private final TripDateRepository tripDateRepository;
    private final BookingRepository bookingRepository;
    private final OrganizerRepository organizerRepository;
    private final PhotoStorage photoStorage;
    private final Clock clock;
    private final String defaultOrganizerName;

    public AdminTourService(TourRepository tourRepository,
                            TripDateRepository tripDateRepository,
                            BookingRepository bookingRepository,
                            OrganizerRepository organizerRepository,
                            PhotoStorage photoStorage,
                            Clock clock,
                            @Value("${kettik.default-organizer:Kettik}") String defaultOrganizerName) {
        this.tourRepository = tourRepository;
        this.tripDateRepository = tripDateRepository;
        this.bookingRepository = bookingRepository;
        this.organizerRepository = organizerRepository;
        this.photoStorage = photoStorage;
        this.clock = clock;
        this.defaultOrganizerName = defaultOrganizerName;
    }

    // ---------- Туры ----------

    public List<AdminTourResponse> list() {
        return tourRepository.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    public AdminTourResponse get(Long tourId) {
        return toResponse(findTour(tourId));
    }

    /** Новый тур всегда создаётся черновиком. */
    @Transactional
    public AdminTourResponse create(CreateTourRequest request) {
        validatePrices(request);
        Organizer organizer = organizerRepository.findByName(defaultOrganizerName)
                .orElseThrow(() -> new NotFoundException("Организатор " + defaultOrganizerName + " не найден"));
        Tour tour = new Tour(organizer, request.name().trim(), request.country(), request.kind(), request.durationDays(),
                request.price(), request.oldPrice(), blankToNull(request.place()), blankToNull(request.description()),
                cleanIncluded(request.included()));
        applyRules(tour, request);
        tour.unpublish();
        return toResponse(tourRepository.save(tour));
    }

    @Transactional
    public AdminTourResponse update(Long tourId, CreateTourRequest request) {
        validatePrices(request);
        Tour tour = findTour(tourId);
        tour.updateDetails(request.name().trim(), request.country(), request.kind(), request.durationDays(),
                request.price(), request.oldPrice(), blankToNull(request.place()), blankToNull(request.description()),
                cleanIncluded(request.included()));
        applyRules(tour, request);
        return toResponse(tour);
    }

    @Transactional
    public AdminTourResponse publish(Long tourId) {
        Tour tour = findTour(tourId);
        tour.publish();
        return toResponse(tour);
    }

    @Transactional
    public AdminTourResponse unpublish(Long tourId) {
        Tour tour = findTour(tourId);
        tour.unpublish();
        return toResponse(tour);
    }

    @Transactional
    public void delete(Long tourId) {
        Tour tour = findTour(tourId);
        if (bookingRepository.existsKeptByTourId(tourId, FREE_TO_DELETE)) {
            throw new BookingException("По этому туру есть действующие или оплаченные брони – удалить нельзя, "
                    + "чтобы не потерять историю. Скройте его");
        }
        if (eventRepository != null) eventRepository.deleteAllByTourId(tourId); // сначала история этих броней
        bookingRepository.deleteAllByTourId(tourId); // остались только отменённые без оплаты – их не жалко
        List<String> photos = new ArrayList<>(tour.getPhotos());
        String pdf = tour.getProgramPdf();
        int pdfPages = tour.getProgramPages();
        tripDateRepository.deleteAll(tripDateRepository.findByTourId(tourId));
        tourRepository.delete(tour);
        photos.forEach(photoStorage::delete);
        photoStorage.deletePdf(pdf, pdfPages);
    }

    // ---------- Даты ----------

    @Transactional
    public AdminTourResponse addDate(Long tourId, CreateTripDateRequest request) {
        Tour tour = findTour(tourId);
        if (tripDateRepository.existsByTourIdAndDepartureDate(tourId, request.departureDate())) {
            throw new IllegalArgumentException("У этого тура уже есть выезд на эту дату");
        }
        tripDateRepository.save(new TripDate(tour, request.departureDate(), request.capacity()));
        return toResponse(tour);
    }

    /** Несколько отдельных дат сразу (отмечены в календаре). Даты, которые уже есть, пропускаем. */
    @Transactional
    public ScheduleResult addDates(Long tourId, AddDatesRequest request) {
        Tour tour = findTour(tourId);
        List<LocalDate> created = new ArrayList<>();
        int skipped = 0;
        for (LocalDate date : request.dates().stream().distinct().sorted().toList()) {
            if (tripDateRepository.existsByTourIdAndDepartureDate(tourId, date)) {
                skipped++;
                continue;
            }
            tripDateRepository.save(new TripDate(tour, date, request.capacity()));
            created.add(date);
        }
        return new ScheduleResult(created, skipped);
    }

    /** Расписание: выезды по выбранным дням недели. Даты, которые уже есть, пропускаем. */
    @Transactional
    public ScheduleResult addSchedule(Long tourId, ScheduleRequest request) {
        Tour tour = findTour(tourId);
        LocalDate today = LocalDate.now(clock);
        if (request.from().isBefore(today)) {
            throw new IllegalArgumentException("Начало расписания не может быть в прошлом");
        }
        if (request.to().isBefore(request.from())) {
            throw new IllegalArgumentException("Дата окончания раньше даты начала");
        }
        if (ChronoUnit.DAYS.between(request.from(), request.to()) > MAX_SCHEDULE_DAYS) {
            throw new IllegalArgumentException("Расписание можно задать максимум на год за раз");
        }

        List<LocalDate> created = new ArrayList<>();
        int skipped = 0;
        for (LocalDate day = request.from(); !day.isAfter(request.to()); day = day.plusDays(1)) {
            if (!request.daysOfWeek().contains(day.getDayOfWeek())) continue;
            if (tripDateRepository.existsByTourIdAndDepartureDate(tourId, day)) {
                skipped++;
                continue;
            }
            tripDateRepository.save(new TripDate(tour, day, request.capacity()));
            created.add(day);
        }
        return new ScheduleResult(created, skipped);
    }

    @Transactional
    public AdminTourResponse changeCapacity(Long tripDateId, int capacity) {
        TripDate date = findDateForUpdate(tripDateId);
        date.changeCapacity(capacity);
        return toResponse(date.getTour());
    }

    @Transactional
    public AdminTourResponse deleteDate(Long tripDateId) {
        TripDate date = findDateForUpdate(tripDateId);
        if (bookingRepository.existsKeptByTripDateId(tripDateId, FREE_TO_DELETE)) {
            throw new BookingException("На эту дату есть брони – удалить нельзя. Отмените выезд во вкладке «Выезды»");
        }
        if (eventRepository != null) eventRepository.deleteAllByTripDateId(tripDateId);
        bookingRepository.deleteAllByTripDateId(tripDateId);
        Tour tour = date.getTour();
        tripDateRepository.delete(date);
        tripDateRepository.flush();
        return toResponse(tour);
    }

    // ---------- Фото ----------

    @Transactional
    public AdminTourResponse addPhotos(Long tourId, List<MultipartFile> files) {
        Tour tour = findTour(tourId);
        if (files == null || files.isEmpty()) {
            throw new IllegalArgumentException("Выберите фото");
        }
        if (tour.getPhotos().size() + files.size() > Tour.MAX_PHOTOS) {
            throw new IllegalArgumentException("У тура может быть не больше " + Tour.MAX_PHOTOS + " фото");
        }
        List<String> saved = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                String name = photoStorage.save(file);
                saved.add(name);
                tour.addPhoto(name);
            }
        } catch (RuntimeException e) {
            saved.forEach(photoStorage::delete); // одно фото не подошло — не оставляем на диске уже сохранённые
            throw e;
        }
        return toResponse(tour);
    }

    @Transactional
    public AdminTourResponse deletePhoto(Long tourId, String name) {
        Tour tour = findTour(tourId);
        if (!tour.removePhoto(name)) {
            throw new NotFoundException("У тура нет такого фото");
        }
        photoStorage.delete(name);
        return toResponse(tour);
    }

    @Transactional
    public AdminTourResponse makeCover(Long tourId, String name) {
        Tour tour = findTour(tourId);
        tour.makeCover(name);
        return toResponse(tour);
    }

    // ---------- Вспомогательное ----------

    /** История броней – удаляем вместе с бронями. Через сеттер: в unit-тестах её нет. */
    private BookingEventRepository eventRepository;

    @Autowired(required = false)
    public void setEventRepository(BookingEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    // ---------- PDF с программой ----------

    /** Прикрепить PDF с программой. Если PDF уже был – заменяем, старый файл удаляем. */
    @Transactional
    public AdminTourResponse uploadProgramPdf(Long tourId, MultipartFile file) {
        Tour tour = findTour(tourId);
        String name = photoStorage.savePdf(file);
        int pages = photoStorage.renderPdfPages(name);
        int oldPages = tour.getProgramPages();
        String old = tour.replaceProgramPdf(name, pages);
        photoStorage.deletePdf(old, oldPages);
        return toResponse(tour);
    }

    @Transactional
    public AdminTourResponse deleteProgramPdf(Long tourId) {
        Tour tour = findTour(tourId);
        int oldPages = tour.getProgramPages();
        photoStorage.deletePdf(tour.replaceProgramPdf(null, 0), oldPages);
        return toResponse(tour);
    }

    private void applyRules(Tour tour, CreateTourRequest request) {
        tour.setDepartureRules(Boolean.TRUE.equals(request.guaranteedDeparture()),
                request.minGroupSize() == null ? 1 : request.minGroupSize());
        tour.setMeeting(request.meetingTime(), blankToNull(request.meetingPoint()));
        tour.setMapUrl(blankToNull(request.mapUrl()));
        tour.setNotIncluded(cleanIncluded(request.notIncluded()));
    }

    private static void validatePrices(CreateTourRequest request) {
        if (request.price() != null && request.oldPrice() != null && request.oldPrice() <= request.price()) {
            throw new IllegalArgumentException("Старая цена должна быть больше текущей");
        }
        if (request.price() == null && request.oldPrice() != null) {
            throw new IllegalArgumentException("Нельзя указать старую цену, если цена «по запросу»");
        }
    }

    private static List<String> cleanIncluded(List<String> included) {
        if (included == null) return List.of();
        return included.stream().map(String::trim).filter(s -> !s.isEmpty()).distinct().limit(20).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private AdminTourResponse toResponse(Tour tour) {
        LocalDate from = LocalDate.now(clock).minusDays(7);
        List<AdminTripDateResponse> dates = tour.getId() == null ? List.of()
                : tripDateRepository.findByTourIdAndDepartureDateGreaterThanEqualOrderByDepartureDateAsc(tour.getId(), from)
                .stream()
                .map(d -> new AdminTripDateResponse(d.getId(), d.getDepartureDate(), d.getCapacity(), d.getBookedSeats(),
                        d.getStatus(), bookingRepository.existsKeptByTripDateId(d.getId(), FREE_TO_DELETE)))
                .toList();
        List<PhotoResponse> photos = tour.getPhotos().stream()
                .map(name -> new PhotoResponse(name, DtoMapper.photoUrl(name)))
                .toList();
        boolean hasBookings = tour.getId() != null && bookingRepository.existsKeptByTourId(tour.getId(), FREE_TO_DELETE);
        return new AdminTourResponse(tour.getId(), tour.getName(), tour.getCountry(), tour.getKind(), tour.getDurationDays(),
                tour.getPrice(), tour.getOldPrice(), tour.getPlace(), tour.getDescription(), List.copyOf(tour.getIncluded()),
                tour.isGuaranteedDeparture(), tour.getMinGroupSize(), tour.isPublished(), photos, dates, hasBookings,
                tour.getMeetingTime(), tour.getMeetingPoint(), tour.getMapUrl(), List.copyOf(tour.getNotIncluded()),
                tour.getProgramPdf() == null ? null : DtoMapper.photoUrl(tour.getProgramPdf()),
                DtoMapper.programPages(tour));
    }

    private Tour findTour(Long tourId) {
        return tourRepository.findById(tourId)
                .orElseThrow(() -> new NotFoundException("Тур с id " + tourId + " не найден"));
    }

    private TripDate findDateForUpdate(Long tripDateId) {
        return tripDateRepository.findByIdForUpdate(tripDateId)
                .orElseThrow(() -> new NotFoundException("Дата выезда не найдена"));
    }
}
