package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.NotificationPreferencesRequest;
import com.karan.studysessiontracker.dto.response.NotificationListResponse;
import com.karan.studysessiontracker.dto.response.NotificationPreferencesResponse;
import com.karan.studysessiontracker.dto.response.NotificationResponse;
import com.karan.studysessiontracker.entity.NotificationLog;
import com.karan.studysessiontracker.entity.Task;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.NotificationLogRepository;
import com.karan.studysessiontracker.repository.NotificationRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.service.notification.NotificationChannel;
import com.karan.studysessiontracker.service.notification.ReminderMessage;
import com.karan.studysessiontracker.service.notification.SmsChannel;
import com.karan.studysessiontracker.service.notification.WhatsAppChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final List<NotificationChannel> channels;
    private final NotificationRepository notificationRepository;
    private final NotificationLogRepository logRepository;
    private final UserRepository userRepository;

    public NotificationService(List<NotificationChannel> channels,
                               NotificationRepository notificationRepository,
                               NotificationLogRepository logRepository,
                               UserRepository userRepository) {
        this.channels = channels;
        this.notificationRepository = notificationRepository;
        this.logRepository = logRepository;
        this.userRepository = userRepository;
    }

    /**
     * Sends a task reminder on every channel the user wants, at most once per channel per day.
     *
     * @return how many channels the reminder went out on in this call
     */
    @Transactional
    public int remind(Task task, LocalDate forDate, ReminderMessage message) {
        User user = task.getUser();
        int sent = 0;

        for (NotificationChannel channel : channels) {
            if (!channel.isAvailable() || !channel.wantedBy(user)
                    || logRepository.existsByTaskAndForDateAndChannel(task, forDate, channel.id())) {
                continue;
            }
            try {
                channel.send(user, message);
                logRepository.save(new NotificationLog(task, channel.id(), forDate));
                sent++;
            } catch (RuntimeException e) {
                log.warn("Reminder for task {} failed on {}: {}", task.getId(), channel.id(), e.getMessage());
            }
        }
        return sent;
    }

    @Transactional(readOnly = true)
    public NotificationListResponse list(User user) {
        List<NotificationResponse> items = notificationRepository
                .findByUserOrderByCreatedAtDescIdDesc(user, PageRequest.of(0, 30)).stream()
                .map(NotificationResponse::from)
                .toList();
        return new NotificationListResponse(items, notificationRepository.countByUserAndReadAtIsNull(user));
    }

    @Transactional
    public void markRead(User user, Long id) {
        notificationRepository.markRead(id, user, Instant.now());
    }

    @Transactional
    public void markAllRead(User user) {
        notificationRepository.markAllRead(user, Instant.now());
    }

    public NotificationPreferencesResponse preferences(User user) {
        return new NotificationPreferencesResponse(
                user.isNotifyEmail(), user.isNotifyInApp(), user.isNotifySms(), user.isNotifyWhatsapp(),
                user.getQuietStart(), user.getQuietEnd(), user.getPhone(),
                user.getEmail() != null && user.isEmailVerified(),
                isAvailable(SmsChannel.ID), isAvailable(WhatsAppChannel.ID));
    }

    @Transactional
    public NotificationPreferencesResponse updatePreferences(User current, NotificationPreferencesRequest request) {
        User user = userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        user.setNotifyEmail(request.email());
        user.setNotifyInApp(request.inApp());
        user.setNotifySms(request.sms());
        user.setNotifyWhatsapp(request.whatsapp());
        user.setQuietStart(request.quietStart());
        user.setQuietEnd(request.quietEnd());
        String phone = request.phone() == null || request.phone().isBlank() ? null : request.phone();
        if (phone == null || !phone.equals(user.getPhone())) {
            // A new number has not been proved to be the user's yet; it is confirmed with a texted code.
            user.setPhoneVerified(false);
        }
        user.setPhone(phone);

        return preferences(userRepository.save(user));
    }

    private boolean isAvailable(String channelId) {
        return channels.stream().anyMatch(channel -> channel.id().equals(channelId) && channel.isAvailable());
    }
}
