package com.carrental.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "car_images")
public class CarImage extends Identified {
    public Long carId;
    public String url;
    public String publicId;
    public String mimeType;
    public long sizeBytes;
    @Column(name = "is_primary") public boolean primaryImage;
}
