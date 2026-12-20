package ro.utcn.sportbuddy.users.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

// Poza de profil, ținută în baza de date: discul unui server gratuit (Render) se șterge la fiecare repornire.
// Tabel separat de users, ca octeții pozei să nu fie citiți odată cu utilizatorul.
@Entity
@Table(name = "user_avatars")
public class UserAvatar {

    // numele generat de AvatarStorage: <userId>-<uuid>.<extensie>; același cu users.photo_path
    @Id
    @Column(length = 80)
    private String name;

    @Column(nullable = false, length = 30)
    private String contentType;

    @Column(nullable = false)
    private byte[] data;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected UserAvatar() {}

    public UserAvatar(String name, String contentType, byte[] data) {
        this.name = name;
        this.contentType = contentType;
        this.data = data;
    }

    public String getName() { return name; }
    public String getContentType() { return contentType; }
    public byte[] getData() { return data; }
    public Instant getCreatedAt() { return createdAt; }
}
