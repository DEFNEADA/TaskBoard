package org.minijira.taskapi;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.minijira.taskapi.task.TaskRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability(tracing = false)
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class TaskApiTest {

    private static final String POSTGRES_IMAGE = "postgres:17-alpine";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(POSTGRES_IMAGE);

    private static final long MISSING_TASK_ID = 9999;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TaskRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void healthEndpointReportsUpIncludingDatabase() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));
    }

    @Test
    void metricsEndpointExposesRequestMetrics() throws Exception {
        mockMvc.perform(get("/api/tasks"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/metrics"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http_server_requests_seconds_count")))
                .andExpect(content().string(containsString("uri=\"/api/tasks\"")));
    }

    @Test
    void taskOperationsAreCountedByMethodAndResult() throws Exception {
        createTaskAndGetId("{\"title\":\"Counted\"}");
        mockMvc.perform(delete("/api/tasks/{id}", MISSING_TASK_ID))
                .andExpect(status().isNotFound());

        String metrics = mockMvc.perform(get("/metrics"))
                .andReturn().getResponse().getContentAsString();

        assertThat(metrics.lines().filter(line -> line.startsWith("tasks_operations_total")))
                .anyMatch(line -> line.contains("method=\"create\"") && line.contains("result=\"success\""))
                .anyMatch(line -> line.contains("method=\"delete\"") && line.contains("result=\"failure\""));
    }

    @Test
    void taskOperationDurationIsMeasuredByMethod() throws Exception {
        createTaskAndGetId("{\"title\":\"Timed\"}");

        mockMvc.perform(get("/metrics"))
                .andExpect(content().string(containsString("tasks_operation_duration_seconds_count{method=\"create\"}")));
    }

    @Test
    void newTaskStartsInTodoWithDefaultPriority() throws Exception {
        createTask("{\"title\":\"Write README\",\"assignee\":\"defne\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Write README"))
                .andExpect(jsonPath("$.status").value("TODO"))
                .andExpect(jsonPath("$.priority").value("MEDIUM"))
                .andExpect(jsonPath("$.assignee").value("defne"));
    }

    @Test
    void taskMovesAcrossTheBoardAndCanBeFilteredByStatus() throws Exception {
        long id = createTaskAndGetId("{\"title\":\"Fix login bug\",\"priority\":\"HIGH\"}");
        createTaskAndGetId("{\"title\":\"Other task\"}");

        mockMvc.perform(patch("/api/tasks/{id}/status", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        mockMvc.perform(get("/api/tasks").param("status", "IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/tasks"))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void listIsSortedByPriorityHighestFirst() throws Exception {
        createTaskAndGetId("{\"title\":\"low\",\"priority\":\"LOW\"}");
        createTaskAndGetId("{\"title\":\"high\",\"priority\":\"HIGH\"}");

        mockMvc.perform(get("/api/tasks"))
                .andExpect(jsonPath("$[0].title").value("high"))
                .andExpect(jsonPath("$[1].title").value("low"));
    }

    @Test
    void deletedTaskDisappearsFromTheBoard() throws Exception {
        long id = createTaskAndGetId("{\"title\":\"Temporary\"}");

        mockMvc.perform(delete("/api/tasks/{id}", id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/tasks"))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void unknownTaskReturns404() throws Exception {
        mockMvc.perform(delete("/api/tasks/{id}", MISSING_TASK_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Task " + MISSING_TASK_ID + " not found"));
        mockMvc.perform(patch("/api/tasks/{id}/status", MISSING_TASK_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DONE\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        createTask("{\"title\":\"  \"}")
                .andExpect(status().isBadRequest());
        createTask("{\"title\":\"x\",\"priority\":\"URGENT\"}")
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/tasks").param("status", "WAITING"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unexpectedErrorIsLoggedAsError(CapturedOutput output) {
        // PostgreSQL cannot store the NUL character, so saving this task fails
        assertThatThrownBy(() -> createTask("{\"title\":\"a\\u0000b\"}"));

        assertThat(output.getOut().lines().filter(line -> line.contains("POST /api/tasks -> 500")))
                .singleElement().asString().contains("\"level\":\"ERROR\"");
    }

    private ResultActions createTask(String json) throws Exception {
        return mockMvc.perform(post("/api/tasks")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private long createTaskAndGetId(String json) throws Exception {
        String body = createTask(json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
