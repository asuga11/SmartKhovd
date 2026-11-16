package com.backend.security;

import com.backend.service.RequestService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RequestListQueryTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired RequestService requests;
    @Autowired EntityManagerFactory emf;
    private Long tenant() {
        String key=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO ten_tenants(public_id,name,slug,type,logo_url) VALUES(?,?,?,'ORGANIZATION','test.png')",key,key,key);
        return jdbc.queryForObject("SELECT id FROM ten_tenants WHERE public_id=?",Long.class,key);
    }
    @Test void requestAttachmentsCommentsAndUsersAreBatchedWithoutForeignTenantRows() {
        Long tenant=tenant(), foreign=tenant(); Long firstRequest=null, firstUser=null;
        for (int i=0;i<30;i++) {
            String key=UUID.randomUUID().toString();
            jdbc.update("INSERT INTO users(username,password_hash,full_name,role,is_active,failed_attempts) VALUES(?,'unused',?,'WORKER',TRUE,0)",key,"Employee "+i);
            Long user=jdbc.queryForObject("SELECT id FROM users WHERE username=?",Long.class,key);
            jdbc.update("INSERT INTO departments(tenant_id,code,name,is_active) VALUES(?,?,?,TRUE)",tenant,"C"+i,"Category "+i);
            Long dept=jdbc.queryForObject("SELECT id FROM departments WHERE tenant_id=? AND code=?",Long.class,tenant,"C"+i);
            jdbc.update("INSERT INTO requests(tenant_id,request_code,title,status,requested_by,department_id,created_at) VALUES(?,?,?,'NEW',?,?,CURRENT_TIMESTAMP)",tenant,key,"Request "+i,user,dept);
            Long request=jdbc.queryForObject("SELECT id FROM requests WHERE request_code=?",Long.class,key);
            jdbc.update("INSERT INTO job_files(tenant_id,request_id,file_category,original_file_name,stored_file_name,file_path,file_extension,mime_type,file_size,uploaded_by) VALUES(?,?,'PDF','sample.pdf','sample.pdf','unused','pdf','application/pdf',12,?)",tenant,request,user);
            for (String comment:new String[]{"First","Second"}) jdbc.update("INSERT INTO activity_logs(tenant_id,request_id,log_type,user_id,comment,created_at) VALUES(?,?,'REQUEST_COMMENT',?,?,CURRENT_TIMESTAMP)",tenant,request,user,comment);
            if (firstRequest==null) { firstRequest=request; firstUser=user; }
        }
        jdbc.update("INSERT INTO job_files(tenant_id,request_id,file_category,original_file_name,stored_file_name,file_path,file_extension,mime_type,file_size,uploaded_by) VALUES(?,?,'PDF','foreign.pdf','foreign.pdf','unused','pdf','application/pdf',12,?)",foreign,firstRequest,firstUser);
        jdbc.update("INSERT INTO activity_logs(tenant_id,request_id,log_type,user_id,comment,created_at) VALUES(?,?,'REQUEST_COMMENT',?,'Foreign private comment',CURRENT_TIMESTAMP)",foreign,firstRequest,firstUser);
        var statistics=emf.unwrap(SessionFactory.class).getStatistics(); boolean previous=statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true); statistics.clear(); TenantContextHolder.setTenantId(tenant);
        try {
            var result=requests.all(); assertEquals(30,result.size());
            for (var request:result) {
                assertTrue(request.getRequestedByName().startsWith("Employee "));
                assertTrue(request.getDepartmentName().startsWith("Category "));
                assertEquals(1,request.getAttachments().size());
                assertEquals("sample.pdf",request.getAttachments().getFirst().getOriginalFileName());
                assertTrue(request.getAttachments().getFirst().getUploadedByName().startsWith("Employee "));
                assertEquals(java.util.List.of("First","Second"),request.getComments());
            }
            assertTrue(statistics.getPrepareStatementCount()>0);
            assertTrue(statistics.getPrepareStatementCount()<=6,"Request list query count: "+statistics.getPrepareStatementCount());
        } finally { TenantContextHolder.clear(); statistics.setStatisticsEnabled(previous); }
    }
}
