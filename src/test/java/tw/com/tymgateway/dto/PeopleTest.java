package tw.com.tymgateway.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PeopleTest {

    /** The proxy re-serialises this DTO: a field it lacks is silently dropped and the sheet sync then clears the column. */
    @Test
    void proxyKeepsTheNameParts() throws Exception {
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        People person = mapper.readValue("{\"name\":\"Maya\",\"firstName\":\"真夜\",\"lastName\":\"佐和\"}", People.class);

        assertThat(mapper.writeValueAsString(person)).contains("\"firstName\":\"真夜\"", "\"lastName\":\"佐和\"");
    }
}
