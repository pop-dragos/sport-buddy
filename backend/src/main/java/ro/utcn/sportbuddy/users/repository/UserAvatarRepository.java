package ro.utcn.sportbuddy.users.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ro.utcn.sportbuddy.users.model.UserAvatar;

public interface UserAvatarRepository extends JpaRepository<UserAvatar, String> {
}
