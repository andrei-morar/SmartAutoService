package com.smartautoservice.domain.repository;

import com.smartautoservice.domain.entity.DtcCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DtcCatalogRepository extends JpaRepository<DtcCatalog, Long> {

    List<DtcCatalog> findAllByCodeIn(List<String> codes);

    @Query(value = """
            select d.code as code, d.standard_description as description, count(*) as occurrenceCount
            from dtc_catalog d
            join diagnostic_reports r
              on find_in_set(d.code, replace(replace(r.raw_obd_codes, ' ', ''), '\\n', '')) > 0
            group by d.code, d.standard_description
            order by occurrenceCount desc
            limit 10
            """, nativeQuery = true)
    List<TopFault> findTopFaults();

    interface TopFault {
        String getCode();

        String getDescription();

        Long getOccurrenceCount();
    }
}
