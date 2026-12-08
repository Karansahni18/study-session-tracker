package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.StudySessionRepository;
import com.karan.studysessiontracker.repository.SubjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.karan.studysessiontracker.exception.ResourceInUseException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;

import java.util.List;

@Service
public class SubjectService {

    private final SubjectRepository subjectRepository;
    private final StudySessionRepository studySessionRepository;

    public SubjectService(SubjectRepository subjectRepository,
                          StudySessionRepository studySessionRepository) {
        this.subjectRepository = subjectRepository;
        this.studySessionRepository = studySessionRepository;
    }

    public Subject createSubject(Subject subject) {
        return subjectRepository.save(subject);
    }
    
    public List<Subject> getSubjectsForUser(User user) {
        return subjectRepository.findByUser(user);
    }

    public Subject getSubjectByIdForUser(Long subjectId, User user) {

        Subject subject = subjectRepository.findById(subjectId)
        .orElseThrow(() -> new ResourceNotFoundException("Subject not found"));

        if(!subject.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("You do not have permission to use this subject");
        }

        return subject;
    }

    @Transactional
    public Subject updateSubject(Long subjectId, String newName, User user) {

        Subject subject = getSubjectByIdForUser(subjectId, user);
        subject.setName(newName);
        return subjectRepository.save(subject);
    }

    @Transactional
    public void deleteSubject(Long subjectId, User user) {

        Subject subject = getSubjectByIdForUser(subjectId, user);

        if (studySessionRepository.existsBySubject(subject)) {
            throw new ResourceInUseException("Subject still has study sessions and cannot be deleted");
        }

        subjectRepository.delete(subject);
    }
}