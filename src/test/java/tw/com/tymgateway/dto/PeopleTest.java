package tw.com.tymgateway.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PeopleTest {
    @Test
    void proxySerializesOnlyCanonicalTitle() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        People legacy = mapper.readValue("{\"knownAs\":\"Legacy\"}", People.class);
        assertThat(mapper.writeValueAsString(legacy)).contains("\"title\":\"Legacy\"").doesNotContain("\"knownAs\"");
        People current = mapper.readValue("{\"title\":\"Current\",\"knownAs\":\"Legacy\"}", People.class);
        assertThat(current.getTitle()).isEqualTo("Current");
    }


    /** The proxy re-serialises this DTO: a field it lacks is silently dropped and the sheet sync then clears the column. */
    @Test
    void proxyKeepsTheNameParts() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        People person = mapper.readValue("{\"name\":\"Maya\",\"firstName\":\"真夜\",\"lastName\":\"佐和\"}", People.class);

        assertThat(mapper.writeValueAsString(person)).contains("\"firstName\":\"真夜\"", "\"lastName\":\"佐和\"");
    }
}
