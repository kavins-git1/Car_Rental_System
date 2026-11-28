package com.carrental.service;

import com.carrental.dto.car.CarDtos.VehicleView;
import com.carrental.entity.*;
import com.carrental.enums.States.Car;
import com.carrental.exception.ApiException;
import com.carrental.repository.Store;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import static org.springframework.transaction.annotation.Isolation.READ_COMMITTED;

@Service
public class CarImages {
    private record Photo(byte[] bytes, String format) {}

    private final Store store;
    private final CarService cars;
    private final CloudinaryClient cloud;
    private final Audit audit;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public CarImages(Store store, CarService cars, CloudinaryClient cloud, Audit audit, JdbcTemplate jdbc, TransactionTemplate tx) {
        this.store = store;
        this.cars = cars;
        this.cloud = cloud;
        this.audit = audit;
        this.jdbc = jdbc;
        this.tx = tx;
    }

    @Transactional(isolation = READ_COMMITTED)
    public VehicleView upload(long actor, long id, List<MultipartFile> files, int primary) {
        if (files.isEmpty() || files.size() > 5 || primary < -1 || primary >= files.size()) {
            throw ApiException.bad("Choose up to five images and a valid cover image");
        }
        var photos = files.stream().map(CarImages::validate).toList();
        var car = editable(id);
        var current = cars.images(id);
        if (current.size() + files.size() > 8) throw ApiException.bad("A car can have at most eight images");
        var uploadedIds = new ArrayList<String>();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) for (String publicId : uploadedIds) {
                    try {
                        cloud.delete(publicId);
                    } catch (RuntimeException ex) {
                        LoggerFactory.getLogger(getClass()).warn("Could not clean up image {}", publicId);
                    }
                }
            }
        });
        int selected = current.isEmpty() && primary == -1 ? 0 : primary;
        if (selected >= 0) current.forEach(image -> image.primaryImage = false);
        for (int i = 0; i < photos.size(); i++) {
            var photo = photos.get(i);
            var image = new CarImage();
            image.carId = id;
            image.publicId = "car-rental/" + UUID.randomUUID();
            uploadedIds.add(image.publicId);
            image.url = cloud.upload(photo.bytes(), photo.format(), image.publicId);
            image.mimeType = "image/" + photo.format();
            image.sizeBytes = photo.bytes().length;
            image.primaryImage = i == selected;
            store.add(image);
        }
        audit.record(actor, "CAR_IMAGES_UPLOADED", id);
        return CarService.view(car, cars.images(id));
    }

    @Transactional(isolation = READ_COMMITTED)
    public VehicleView primary(long actor, long id, long imageId) {
        var car = editable(id);
        var images = cars.images(id);
        if (images.stream().noneMatch(image -> image.id == imageId)) throw ApiException.missing();
        images.forEach(image -> image.primaryImage = image.id == imageId);
        audit.record(actor, "CAR_IMAGE_PRIMARY", id);
        return CarService.view(car, cars.images(id));
    }

    @Transactional(isolation = READ_COMMITTED)
    public VehicleView remove(long actor, long id, long imageId) {
        var car = editable(id);
        var images = cars.images(id);
        var image = images.stream().filter(value -> value.id == imageId).findFirst().orElseThrow(ApiException::missing);
        if (images.size() == 1 && car.status == Car.ACTIVE) throw ApiException.conflict("An active listing needs a photo");
        if (image.primaryImage) images.stream().filter(value -> value.id != imageId).findFirst().ifPresent(value -> value.primaryImage = true);
        jdbc.update("INSERT INTO image_deletions(public_id, created_at) VALUES (?, CURRENT_TIMESTAMP)", image.publicId);
        store.remove(image);
        audit.record(actor, "CAR_IMAGE_REMOVED", id);
        return CarService.view(car, cars.images(id));
    }

    @Scheduled(fixedDelay = 120000)
    public void deleteRemoved() {
        var ids = jdbc.queryForList("SELECT public_id FROM image_deletions ORDER BY created_at LIMIT 20", String.class);
        for (var id : ids) {
            try {
                cloud.delete(id);
                tx.executeWithoutResult(status -> jdbc.update("DELETE FROM image_deletions WHERE public_id = ?", id));
            } catch (RuntimeException ex) {
                LoggerFactory.getLogger(getClass()).warn("Image deletion will be retried for {}", id);
            }
        }
    }

    private Vehicle editable(long id) {
        var car = store.lock(Vehicle.class, id);
        if (car.status == Car.ARCHIVED) throw ApiException.conflict("Archived cars cannot be edited");
        return car;
    }

    private static Photo validate(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) throw ApiException.bad("Each image must be 5 MB or smaller");
        try {
            byte[] bytes = file.getBytes();
            try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
                var readers = ImageIO.getImageReaders(input);
                if (readers.hasNext()) {
                    var reader = readers.next();
                    try {
                        reader.setInput(input, true, true);
                        var format = reader.getFormatName().toLowerCase(Locale.ROOT);
                        if ((format.equals("jpeg") || format.equals("png"))
                            && (long) reader.getWidth(0) * reader.getHeight(0) <= 25_000_000) return new Photo(bytes, format);
                    } finally {
                        reader.dispose();
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            throw ApiException.bad("The selected image could not be read");
        }
        throw ApiException.bad("Choose JPEG or PNG images under 25 megapixels");
    }
}
