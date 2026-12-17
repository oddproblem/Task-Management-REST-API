package com.argha.taskapi.repository;

import com.argha.taskapi.model.Priority;
import com.argha.taskapi.model.Task;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByUserId(Long userId);

    /**
     * Filtered, paginated task search. Every filter is optional: a null argument means "no filter".
     * {@code userId == null} searches every user's tasks and is only reachable from the admin endpoint.
     * The casts give PostgreSQL a type for the date parameters; without them a date filter fails with
     * "could not determine data type of parameter".
     */
    @Query("""
            select t from Task t
            where (:userId is null or t.user.id = :userId)
              and (:completed is null or t.completed = :completed)
              and (:priority is null or t.priority = :priority)
              and (cast(:dueFrom as LocalDate) is null or t.dueDate >= :dueFrom)
              and (cast(:dueTo as LocalDate) is null or t.dueDate <= :dueTo)
            """)
    Page<Task> search(@Param("userId") Long userId,
                      @Param("completed") Boolean completed,
                      @Param("priority") Priority priority,
                      @Param("dueFrom") LocalDate dueFrom,
                      @Param("dueTo") LocalDate dueTo,
                      Pageable pageable);
}
