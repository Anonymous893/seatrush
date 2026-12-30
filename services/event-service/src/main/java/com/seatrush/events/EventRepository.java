package com.seatrush.events;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    /** Full-text search over title, category and description, best match first and then soonest. */
    @Query(nativeQuery = true, value = """
            select * from event e
            where e.status = 'PUBLISHED' and e.starts_at > now()
              and (:category = '' or e.category = :category)
              and (:q = '' or e.search_vector @@ websearch_to_tsquery('english', :q) or e.title ilike '%' || :q || '%')
            order by case when :q = '' then 0
                          else ts_rank(e.search_vector, websearch_to_tsquery('english', :q)) end desc, e.starts_at, e.id
            """, countQuery = """
            select count(*) from event e
            where e.status = 'PUBLISHED' and e.starts_at > now()
              and (:category = '' or e.category = :category)
              and (:q = '' or e.search_vector @@ websearch_to_tsquery('english', :q) or e.title ilike '%' || :q || '%')
            """)
    Page<Event> search(String q, String category, Pageable page);

    List<Event> findByOrganizerIdOrderByStartsAtDesc(String organizerId);
}
