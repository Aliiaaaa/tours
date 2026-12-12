package com.kettik.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Турфирма-организатор.
 * Сейчас она одна (Kettik), но благодаря этой таблице сайт потом
 * легко превратить в агрегатор туров от разных фирм.
 */
@Entity
@Table(name = "organizers")
public class Organizer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String phone;

    private String instagram;

    protected Organizer() {
        // нужен для JPA
    }

    public Organizer(String name, String phone, String instagram) {
        this.name = name;
        this.phone = phone;
        this.instagram = instagram;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getInstagram() { return instagram; }

    public void setName(String name) { this.name = name; }
    public void setPhone(String phone) { this.phone = phone; }
    public void setInstagram(String instagram) { this.instagram = instagram; }
}
