package sp.sd.fileoperations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import hudson.FilePath;
import hudson.model.FreeStyleBuild;
import hudson.model.FreeStyleProject;
import hudson.model.Result;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.jvnet.hudson.test.JenkinsRule;
import org.jvnet.hudson.test.WithoutJenkins;
import org.jvnet.hudson.test.junit.jupiter.WithJenkins;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@WithJenkins
class FilePropertiesToJsonOperationTest {

    private JenkinsRule jenkins;

    @BeforeEach
    void setUp(JenkinsRule rule) {
        jenkins = rule;
    }

    @Test
    @WithoutJenkins
    void testGetters() {
        FilePropertiesToJsonOperation operation = new FilePropertiesToJsonOperation("source.properties", "target.json");
        assertEquals("source.properties", operation.getSourceFile());
        assertEquals("target.json", operation.getTargetFile());
    }

    @Test
    void testRunOperationWithValidFile() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject("test-properties-to-json");

        // Get the workspace
        FilePath workspace = jenkins.jenkins.getWorkspaceFor(project);

        // Create a properties file in the workspace
        FilePath propsFile = workspace.child("test.properties");

        // Create properties content
        Properties props = new Properties();
        props.setProperty("stringProp", "value");
        props.setProperty("intProp", "123");
        props.setProperty("floatProp", "123.45");
        props.setProperty("boolProp", "true");

        // Save properties to file using FilePath API
        try (OutputStream os = propsFile.write()) {
            props.store(os, "Test Properties");
        }

        // Make sure the target file exists first
        FilePath targetFile = workspace.child("output.json");
        targetFile.write("{}", "UTF-8");

        // Configure the operation
        List<FileOperation> operations = new ArrayList<>();
        operations.add(new FilePropertiesToJsonOperation("test.properties", "output.json"));

        // Add the operation to the project
        project.getBuildersList().add(new FileOperationsBuilder(operations));

        // Run the build
        FreeStyleBuild build = project.scheduleBuild2(0).get();

        // Assert build success
        assertEquals(Result.SUCCESS, build.getResult());

        // Verify JSON file exists and contains correct content
        FilePath jsonFile = workspace.child("output.json");
        assertTrue(jsonFile.exists());

        // Parse and verify JSON content
        ObjectMapper mapper = new ObjectMapper();
        JsonNode jsonNode = mapper.readTree(jsonFile.read());
        assertEquals("value", jsonNode.get("stringProp").asString());
        assertEquals(123, jsonNode.get("intProp").asInt());
        assertEquals(123.45f, jsonNode.get("floatProp").floatValue(), 0.001);
        assertTrue(jsonNode.get("boolProp").asBoolean());
    }

    @Test
    void shouldKeepValueOfLargeAndPreciseNumbers() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject("test-properties-numbers");
        FilePath workspace = jenkins.jenkins.getWorkspaceFor(project);
        workspace.child("test.properties").write("""
                        timestamp=1765950000000
                        huge=123456789012345678901234567890
                        decimal=1234567.89
                        """, "UTF-8");
        FilePath targetFile = workspace.child("output.json");
        targetFile.write("{}", "UTF-8");
        project.getBuildersList()
                .add(new FileOperationsBuilder(
                        List.of(new FilePropertiesToJsonOperation("test.properties", "output.json"))));

        jenkins.buildAndAssertSuccess(project);

        String json = targetFile.readToString();
        assertTrue(json.contains("\"timestamp\":1765950000000"), json);
        assertTrue(json.contains("\"huge\":123456789012345678901234567890"), json);
        assertTrue(json.contains("\"decimal\":1234567.89"), json);
    }

    @Test
    void testRunOperationWithNonExistentFile() throws Exception {
        FreeStyleProject project = jenkins.createFreeStyleProject("test-properties-nonexistent");

        // Get the workspace
        FilePath workspace = jenkins.jenkins.getWorkspaceFor(project);

        // Create target file with content
        FilePath targetFile = workspace.child("output.json");
        targetFile.write("{\"test\":\"original\"}", "UTF-8");

        // Configure the operation with non-existent source file
        List<FileOperation> operations = new ArrayList<>();
        operations.add(new FilePropertiesToJsonOperation("nonexistent.properties", "output.json"));

        // Add the operation to the project
        project.getBuildersList().add(new FileOperationsBuilder(operations));

        // Run the build
        FreeStyleBuild build = project.scheduleBuild2(0).get();

        // Assert build failure due to missing file
        assertEquals(Result.FAILURE, build.getResult());
    }
}
