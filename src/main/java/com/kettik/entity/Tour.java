package com.kettik.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Тур — это «товар»: Сары-Челек, Ала-Арча и т.д.
 * У одного тура может быть много дат выезда (см. TripDate).
 */
@Entity
@Table(name = "tours")
public class Tour {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organizer_id")
    private Organizer organizer;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Country country;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TourKind kind;

    /** Сколько дней длится тур (1 для однодневных). */
    @Column(nullable = false)
    private int durationDays;

    /** Цена за человека в сомах. null — «цена по запросу». */
    private Integer price;

    /** Старая цена, если сейчас скидка. */
    private Integer oldPrice;

    private String place;

    @Column(length = 2000)
    private String description;

    /**
     * Гарантированный выезд: тур едет при любом наборе (например, Узбекистан с фиксированными датами).
     * Такие выезды сразу подтверждены, и отменить их из-за недобора нельзя.
     */
    @Column(nullable = false)
    private boolean guaranteedDeparture;

    /** Минимум человек, при котором выезд подтверждается (для туров «под набор»). */
    @Column(nullable = false)
    private int minGroupSize = 1;

    /**
     * Опубликован ли тур на сайте. Новый тур из админки — черновик (false), пока админ его не опубликует.
     * default true — чтобы уже существующие в базе туры остались видимыми после добавления колонки.
     */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean published = true;

    /** Фотографии тура (имена файлов). Первая — обложка. */
    @ElementCollection
    @CollectionTable(name = "tour_photos", joinColumns = @JoinColumn(name = "tour_id"))
    @OrderColumn(name = "position")
    @Column(name = "file_name", length = 100)
    private List<String> photos = new ArrayList<>();

    /** Что входит в стоимость: трансфер, питание, гид... */
    @ElementCollection
    @CollectionTable(name = "tour_included", joinColumns = @JoinColumn(name = "tour_id"))
    @OrderColumn(name = "position")
    @Column(name = "item")
    private List<String> included = new ArrayList<>();

    /** Время сбора в день выезда (например, 07:00). null — менеджер сообщит сам. */
    private LocalTime meetingTime;

    /** Место сбора: «ЖД вокзал Бишкек-2, у главного входа». */
    @Column(length = 200)
    private String meetingPoint;

    /** Ссылка на место сбора в 2ГИС (или другой карте). Необязательно; уходит клиенту в Telegram. */
    @Column(length = 500)
    private String mapUrl;

    /** Чего нет в стоимости: перелёт, еда в дороге, снаряжение... */
    @ElementCollection
    @CollectionTable(name = "tour_not_included", joinColumns = @JoinColumn(name = "tour_id"))
    @OrderColumn(name = "position")
    @Column(name = "item")
    private List<String> notIncluded = new ArrayList<>();

    /** Программа тура в PDF (имя файла в папке uploads) или null. */
    @Column(length = 100)
    private String programPdf;

    /** Сколько страниц PDF удалось превратить в картинки (0 – показываем только кнопки «Открыть» и «Скачать»). */
    @Column(columnDefinition = "integer default 0")
    private Integer programPages = 0;

    protected Tour() {
        // нужен для JPA
    }

    public Tour(Organizer organizer, String name, Country country, TourKind kind, int durationDays,
                Integer price, Integer oldPrice, String place, String description, List<String> included) {
        this.organizer = organizer;
        this.name = name;
        this.country = country;
        this.kind = kind;
        this.durationDays = durationDays;
        this.price = price;
        this.oldPrice = oldPrice;
        this.place = place;
        this.description = description;
        if (included != null) {
            this.included = new ArrayList<>(included);
        }
    }

    public static final int MAX_PHOTOS = 10;

    /** Изменить данные тура из админки. */
    public void updateDetails(String name, Country country, TourKind kind, int durationDays, Integer price,
                              Integer oldPrice, String place, String description, List<String> included) {
        this.name = name;
        this.country = country;
        this.kind = kind;
        this.durationDays = durationDays;
        this.price = price;
        this.oldPrice = oldPrice;
        this.place = place;
        this.description = description;
        this.included.clear();
        if (included != null) {
            this.included.addAll(included);
        }
    }

    public void setMeeting(LocalTime meetingTime, String meetingPoint) {
        this.meetingTime = meetingTime;
        this.meetingPoint = meetingPoint;
    }

    public void setNotIncluded(List<String> items) {
        this.notIncluded.clear();
        if (items != null) this.notIncluded.addAll(items);
    }

    /** Прикрепить PDF с программой и число его страниц-картинок. Возвращает имя старого файла (удалить с диска) или null. */
    public String replaceProgramPdf(String fileName, int pages) {
        String old = this.programPdf;
        this.programPdf = fileName;
        this.programPages = fileName == null ? 0 : pages;
        return old;
    }

    public void publish() {
        this.published = true;
    }

    public void unpublish() {
        this.published = false;
    }

    public void addPhoto(String fileName) {
        if (photos.size() >= MAX_PHOTOS) {
            throw new IllegalStateException("У тура может быть не больше " + MAX_PHOTOS + " фото");
        }
        photos.add(fileName);
    }

    public boolean removePhoto(String fileName) {
        return photos.remove(fileName);
    }

    /** Сделать фото обложкой — переносим его на первое место. */
    public void makeCover(String fileName) {
        if (!photos.remove(fileName)) {
            throw new IllegalArgumentException("У тура нет такого фото");
        }
        photos.add(0, fileName);
    }

    /** Задать условия выезда: гарантированный или «под набор» с минимумом группы. */
    public void setDepartureRules(boolean guaranteed, int minGroupSize) {
        if (minGroupSize < 1) {
            throw new IllegalArgumentException("Минимум группы — хотя бы 1 человек");
        }
        this.guaranteedDeparture = guaranteed;
        this.minGroupSize = guaranteed ? 1 : minGroupSize;
    }

    /** Есть ли у тура фиксированная цена (а не «по запросу»). */
    public boolean hasPrice() {
        return price != null;
    }

    public Long getId() { return id; }
    public Organizer getOrganizer() { return organizer; }
    public String getName() { return name; }
    public Country getCountry() { return country; }
    public TourKind getKind() { return kind; }
    public int getDurationDays() { return durationDays; }
    public Integer getPrice() { return price; }
    public Integer getOldPrice() { return oldPrice; }
    public String getPlace() { return place; }
    public String getDescription() { return description; }
    public List<String> getIncluded() { return included; }
    public boolean isGuaranteedDeparture() { return guaranteedDeparture; }
    public boolean isPublished() { return published; }
    public List<String> getPhotos() { return photos; }
    public int getMinGroupSize() { return minGroupSize; }
    public LocalTime getMeetingTime() { return meetingTime; }
    public String getMeetingPoint() { return meetingPoint; }
    public String getMapUrl() { return mapUrl; }
    public void setMapUrl(String mapUrl) { this.mapUrl = mapUrl; }
    public List<String> getNotIncluded() { return notIncluded; }
    public String getProgramPdf() { return programPdf; }
    public int getProgramPages() { return programPages == null ? 0 : programPages; }

    public void setName(String name) { this.name = name; }
    public void setPrice(Integer price) { this.price = price; }
    public void setOldPrice(Integer oldPrice) { this.oldPrice = oldPrice; }
    public void setPlace(String place) { this.place = place; }
    public void setDescription(String description) { this.description = description; }
}
