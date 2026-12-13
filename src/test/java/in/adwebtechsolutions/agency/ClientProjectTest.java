package in.adwebtechsolutions.agency;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class ClientProjectTest {
 @Autowired MockMvc mvc;
 @Autowired ClientProjectController controller;
 @Test void requiresAdmin() throws Exception {
  mvc.perform(get("/api/admin/clients")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/projects")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/project-summary")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/clients").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
 }
 @Test void storesAndUpdatesLinkedRecords(){
  var client=new ClientProjectController.ClientInput("Integration Gym","Test Owner","owner@example.test","","");
  long clientId=controller.createClient(client).get("id");
  controller.updateClient(clientId,new ClientProjectController.ClientInput("Integration Gym","Updated Owner","owner@example.test","",""));
  var found=controller.clients(0,"integration gym").items().stream().filter(c->c.id()==clientId).findFirst().orElseThrow();
  org.junit.jupiter.api.Assertions.assertEquals("Updated Owner",found.contactName());
  var budget=new java.math.BigDecimal("4999.50");
  var due=java.time.LocalDate.of(2027,1,15);
  long projectId=controller.createProject(new ClientProjectController.ProjectInput(clientId,"Gym website","Responsive site",budget,due,ClientProjectController.Stage.IN_PROGRESS,25)).get("id");
  controller.updateProject(projectId,new ClientProjectController.ProjectInput(clientId,"Gym website","Responsive site",budget,due,ClientProjectController.Stage.COMPLETED,25));
  var project=controller.projects(0,"Gym website",ClientProjectController.Stage.COMPLETED).items().stream().filter(p->p.id()==projectId).findFirst().orElseThrow();
  org.junit.jupiter.api.Assertions.assertEquals(100,project.progress());
  org.junit.jupiter.api.Assertions.assertEquals(budget,project.budget());
  org.junit.jupiter.api.Assertions.assertEquals(due,project.dueDate());
  org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.createProject(new ClientProjectController.ProjectInput(Long.MAX_VALUE,"Invalid client","",budget,due,ClientProjectController.Stage.PLANNED,0)));
 }
}
