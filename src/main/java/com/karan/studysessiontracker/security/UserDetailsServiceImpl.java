package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class UserDetailsServiceImpl implements UserDetailsService, UserDetailsPasswordService {

    private final UserRepository userRepository;

    public UserDetailsServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Accepts either a username or an email address. */
    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        User user = findByIdentifier(identifier)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        return new AppUserPrincipal(user);
    }

    public Optional<User> findByIdentifier(String identifier) {
        if (identifier == null) {
            return Optional.empty();
        }
        String value = identifier.trim();
        if (value.contains("@")) {
            return userRepository.findByEmail(value.toLowerCase(Locale.ROOT));
        }
        return userRepository.findByUsername(value);
    }

    /**
     * Called by Spring Security after a successful login when the stored hash uses an
     * older algorithm (the pre-Argon2 BCrypt hashes), so it is re-hashed transparently.
     */
    @Override
    @Transactional
    public UserDetails updatePassword(UserDetails principal, String newEncodedPassword) {
        User user = userRepository.findByUsername(principal.getUsername())
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        user.setPassword(newEncodedPassword);
        return new AppUserPrincipal(userRepository.save(user));
    }
}
