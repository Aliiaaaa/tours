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

    /** Что входит в стоимость: трансфер, питание, гид... */
    @ElementCollection
    @CollectionTable(name = "tour_included", joinColumns = @JoinColumn(name = "tour_id"))
    @OrderColumn(name = "position")
    @Column(name = "item")
    private List<String> included = new ArrayList<>();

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

    public void setName(String name) { this.name = name; }
    public void setPrice(Integer price) { this.price = price; }
    public void setOldPrice(Integer oldPrice) { this.oldPrice = oldPrice; }
    public void setPlace(String place) { this.place = place; }
    public void setDescription(String description) { this.description = description; }
}
