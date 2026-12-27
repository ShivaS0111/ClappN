package biz.craftline.server.feature.usermanagement.api.controller;

import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.usermanagement.api.dto.MeContextResponse;
import biz.craftline.server.feature.usermanagement.api.dto.MeContextResponse.WorkspaceOption;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeContextControllerTest {
    private EmbeddedDatabase db;
    private MeContextController controller;

    @BeforeEach
    void setUp() {
        db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("CREATE TABLE business (id BIGINT PRIMARY KEY, business_name VARCHAR, status INT)");
        jdbc.execute("CREATE TABLE store (id BIGINT PRIMARY KEY, store_name VARCHAR, business_id BIGINT, status INT)");
        jdbc.execute("INSERT INTO business VALUES (1,'Alpha',1),(2,'Beta',1),(3,'Closed',0)");
        jdbc.execute("""
                INSERT INTO store VALUES (11,'North',1,1),(12,'North',1,0),(13,'South',1,1),
                (14,'Unassigned',1,1),(21,'East',2,1),(31,'Closed branch',3,1)
                """);
        jdbc.execute("ALTER TABLE store ADD country_code VARCHAR(2)");
        jdbc.execute("UPDATE store SET country_code='US' WHERE id=13");
        jdbc.execute("ALTER TABLE store ADD business_type BIGINT");
        jdbc.execute("CREATE TABLE capability_setting (store_id BIGINT,business_id BIGINT,type_id BIGINT,setting_key VARCHAR,setting_value INT)");
        controller = new MeContextController(new NamedParameterJdbcTemplate(jdbc),
                new biz.craftline.server.feature.capability.CapabilityEngine(jdbc));
    }

    @AfterEach
    void tearDown() {
        UserScopeContextHolder.clear();
        db.shutdown();
    }

    private MeContextResponse context(UserScopeContext scope) {
        UserScopeContextHolder.set(scope);
        return controller.getContext().getBody().getData();
    }

    private UserScopeContext.UserScopeContextBuilder employee() {
        return UserScopeContext.builder().userId(7L).permissions(Set.of("store.read"))
                .accessibleBusinessIds(List.of(1L, 2L)).accessibleStoreIds(List.of(11L, 12L, 13L, 21L));
    }

    @Test
    void selectedStoreKeepsAssignedSiblingsAndExcludesInactiveAndForeignStores() {
        var response = context(employee().activeBusinessId(1L).activeStoreId(11L)
                .effectiveStoreIds(List.of(11L)).workspaceStoreIds(List.of(11L, 12L, 13L, 21L)).build());
        assertEquals(List.of(new WorkspaceOption(1L, "Alpha"), new WorkspaceOption(2L, "Beta")),
                response.getWorkspaceBusinesses());
        assertEquals(List.of(new WorkspaceOption(11L, "North", "INR"), new WorkspaceOption(13L, "South", "USD")),
                response.getActiveStoreOptions());
        assertEquals(List.of(12L), response.getInactiveStoreIds());
    }

    @Test
    void inactiveDuplicateLeavesExactlyOneStore() {
        var response = context(employee().activeBusinessId(1L).accessibleBusinessIds(List.of(1L))
                .accessibleStoreIds(List.of(11L, 12L)).workspaceStoreIds(List.of(11L, 12L)).build());
        assertEquals(List.of(new WorkspaceOption(1L, "Alpha")), response.getWorkspaceBusinesses());
        assertEquals(List.of(new WorkspaceOption(11L, "North", "INR")), response.getActiveStoreOptions());
    }

    @Test
    void storeNameRequiresReadPermission() {
        var response = context(employee().permissions(Set.of()).activeBusinessId(2L)
                .workspaceStoreIds(List.of(21L)).build());
        assertEquals(List.of(new WorkspaceOption(21L, null, "INR")), response.getActiveStoreOptions());
    }

    @Test
    void noSelectionOrNoAssignmentsDoesNotExposeStores() {
        assertTrue(context(employee().build()).getActiveStoreOptions().isEmpty());
        assertTrue(context(employee().activeBusinessId(1L).workspaceStoreIds(List.of()).build())
                .getActiveStoreOptions().isEmpty());
    }

    @Test
    void unrestrictedSelectionStillRespectsBusinessAndStatus() {
        var admin = UserScopeContext.builder().unrestricted(true);
        assertTrue(context(admin.build()).getActiveStoreOptions().isEmpty());
        assertTrue(context(admin.activeBusinessId(3L).build()).getActiveStoreOptions().isEmpty());
        assertEquals(List.of(new WorkspaceOption(21L, "East", "INR")),
                context(admin.activeBusinessId(2L).build()).getActiveStoreOptions());
    }
}
