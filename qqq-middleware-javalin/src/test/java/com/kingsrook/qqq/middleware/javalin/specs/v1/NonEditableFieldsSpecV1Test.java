/*
 * QQQ - Low-code Application Framework for Engineers.
 * Copyright (C) 2021-2026.  Kingsrook, LLC
 * 651 N Broad St Ste 205 # 6917 | Middletown DE 19709 | United States
 * contact@kingsrook.com
 * https://github.com/Kingsrook/
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.kingsrook.qqq.middleware.javalin.specs.v1;


import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.kingsrook.qqq.backend.core.actions.tables.InsertAction;
import com.kingsrook.qqq.backend.core.actions.tables.QueryAction;
import com.kingsrook.qqq.backend.core.context.CapturedContext;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.exceptions.QException;
import com.kingsrook.qqq.backend.core.model.actions.tables.insert.InsertInput;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QueryInput;
import com.kingsrook.qqq.backend.core.model.data.QRecord;
import com.kingsrook.qqq.backend.core.model.metadata.QInstance;
import com.kingsrook.qqq.backend.core.model.metadata.fields.DynamicDefaultValueBehavior;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldType;
import com.kingsrook.qqq.backend.core.model.metadata.tables.QTableMetaData;
import com.kingsrook.qqq.backend.core.model.session.QSystemUserSession;
import com.kingsrook.qqq.backend.core.utils.JsonUtils;
import com.kingsrook.qqq.middleware.javalin.TestUtils;
import com.kingsrook.qqq.middleware.javalin.specs.AbstractEndpointSpec;
import com.kingsrook.qqq.middleware.javalin.specs.SpecTestBase;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** The table routes do not let a person change a field that is not editable:
 ** a save that would change one is answered with 400 and a message that names
 ** the field and does not repeat the value, and nothing is stored; a save that
 ** sends the stored value back is stored.  A create is not held to it: the
 ** record is created with the values it is given.
 *******************************************************************************/
class NonEditableFieldsSpecV1Test extends SpecTestBase
{
   private static final String TABLE = "ledgerWithAStatus";



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected AbstractEndpointSpec<?, ?, ?> getSpec()
   {
      return new TableUpdateSpecV1();
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected List<AbstractEndpointSpec<?, ?, ?>> getAdditionalSpecs()
   {
      return (List.of(new TableInsertSpecV1()));
   }



   /***************************************************************************
    **
    ***************************************************************************/
   @Override
   protected String getVersion()
   {
      return "v1";
   }



   /***************************************************************************
    ** The standard instance, with a table whose status is not editable; the
    ** owner and the species of a pet are not editable either.
    ***************************************************************************/
   @Override
   protected QInstance defineQInstance() throws QException
   {
      QInstance qInstance = TestUtils.defineInstance();
      qInstance.getTable(TestUtils.TABLE_NAME_PERSON).getField("photoFileName").setIsEditable(false);
      qInstance.getTable(TestUtils.TABLE_NAME_PET).getField("ownerPersonId").setIsEditable(false);
      qInstance.getTable(TestUtils.TABLE_NAME_PET).getField("species").setIsEditable(false);
      qInstance.addTable(new QTableMetaData()
         .withName(TABLE)
         .withLabel("Ledger")
         .withBackendName(TestUtils.BACKEND_NAME_MEMORY)
         .withPrimaryKeyField("id")
         .withField(new QFieldMetaData("id", QFieldType.INTEGER).withLabel("Id").withIsEditable(false))
         .withField(new QFieldMetaData("name", QFieldType.STRING).withLabel("Name"))
         .withField(new QFieldMetaData("status", QFieldType.STRING).withLabel("Status").withIsEditable(false).withDefaultValue("NEW"))
         .withField(new QFieldMetaData("createDate", QFieldType.DATE_TIME).withLabel("Create Date").withIsEditable(false).withBehavior(DynamicDefaultValueBehavior.CREATE_DATE))
         .withField(new QFieldMetaData("modifyDate", QFieldType.DATE_TIME).withLabel("Modify Date").withIsEditable(false).withBehavior(DynamicDefaultValueBehavior.MODIFY_DATE)));
      return (qInstance);
   }



   /*******************************************************************************
    ** A save that would change the status, or the create date, is answered with
    ** 400; the message names the field and does not repeat the value; nothing
    ** of the save is stored.
    *******************************************************************************/
   @Test
   void aSaveThatWouldChangeAFieldThatIsNotEditableIsRefused() throws Exception
   {
      seed();
      List<String> before = rows();

      HttpResponse<String> status = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/1")
         .multiPartContent().field("name", "Changed").field("status", "FORGED").asString();
      assertThat(status.getStatus()).as(status.getBody()).isEqualTo(400);
      assertThat(status.getBody()).contains("Status cannot be changed.").doesNotContain("FORGED");
      assertThat(JsonUtils.toJSONObject(status.getBody()).getJSONArray("fieldErrors").getJSONObject(0).getString("field")).as("the answer names the field, for a client to show it there").isEqualTo("status");
      assertThat(rows()).as("not even the name is stored").isEqualTo(before);

      HttpResponse<String> createDate = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/1")
         .multiPartContent().field("name", "Changed").field("createDate", "2001-01-01T00:00:00Z").asString();
      assertThat(createDate.getStatus()).as(createDate.getBody()).isEqualTo(400);
      assertThat(createDate.getBody()).contains("Create Date cannot be changed.").doesNotContain("2001");
      assertThat(rows()).isEqualTo(before);

      /////////////////////////////////////////////////////////////////////////////
      // a record that is not there is answered as not found, the same with a   //
      // value for such a field as without one                                  //
      /////////////////////////////////////////////////////////////////////////////
      HttpResponse<String> notThere = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/99")
         .multiPartContent().field("name", "Changed").field("status", "FORGED").asString();
      HttpResponse<String> notThereWithout = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/99")
         .multiPartContent().field("name", "Changed").asString();
      assertThat(notThere.getStatus()).as(notThere.getBody()).isEqualTo(404);
      assertThat(notThere.getBody()).doesNotContain("FORGED").doesNotContain("cannot be changed");
      assertThat(notThereWithout.getStatus()).as(notThereWithout.getBody()).isEqualTo(404);
      assertThat(rows()).isEqualTo(before);
   }



   /*******************************************************************************
    ** A save that sends the stored values back with a change is stored.
    *******************************************************************************/
   @Test
   void aSaveThatSendsTheStoredValuesBackIsStored() throws Exception
   {
      seed();
      String created = stored().get(0).getValueInstant("createDate").toString();

      HttpResponse<String> save = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/1")
         .multiPartContent().field("name", "Changed").field("status", "OPEN").field("createDate", created).field("id", "1").asString();
      assertThat(save.getStatus()).as(save.getBody()).isEqualTo(200);
      assertThat(rows()).containsExactly("1 Changed OPEN");
   }



   /*******************************************************************************
    ** A form sends a line break in a text value as CR LF, whatever is stored: a
    ** record whose text that is not editable has two lines is sent back whole by
    ** a form, and is stored.
    *******************************************************************************/
   @Test
   void aFormThatSendsTextOfTwoLinesBackIsStored() throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
      {
         InsertInput insertInput = new InsertInput(TABLE);
         insertInput.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 1).withValue("name", "One").withValue("status", "line one\nline two"))));
         new InsertAction().execute(insertInput).getRecords().forEach(record -> assertThat(record.getErrors()).isEmpty());
      });

      HttpResponse<String> save = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/1")
         .multiPartContent().field("name", "Changed").field("status", "line one\r\nline two").asString();
      assertThat(save.getStatus()).as(save.getBody()).isEqualTo(200);
      assertThat(rows()).as("the record is stored, the text is left as it is stored").containsExactly("1 Changed line one\nline two");

      HttpResponse<String> changed = Unirest.patch(getBaseUrlAndPath() + "/table/" + TABLE + "/1")
         .multiPartContent().field("status", "line one\r\nline three").asString();
      assertThat(changed.getStatus()).as(changed.getBody()).isEqualTo(400);
   }



   /*******************************************************************************
    ** A create that carries a status is stored with it; one that carries none
    ** gets the field's default.  The create date is the server's, whatever is
    ** sent.  The record that was created is then held to the rule: a save that
    ** would change its status is refused.
    *******************************************************************************/
   @Test
   void aCreateThatCarriesAFieldThatIsNotEditableIsStored() throws Exception
   {
      seed();

      HttpResponse<String> withAStatus = Unirest.post(getBaseUrlAndPath() + "/table/" + TABLE)
         .multiPartContent().field("name", "Two").field("status", "PAID").field("createDate", "2001-01-01T00:00:00Z").asString();
      assertThat(withAStatus.getStatus()).as(withAStatus.getBody()).isEqualTo(200);
      HttpResponse<String> without = Unirest.post(getBaseUrlAndPath() + "/table/" + TABLE).multiPartContent().field("name", "Three").asString();
      assertThat(without.getStatus()).as(without.getBody()).isEqualTo(200);
      assertThat(rows()).containsExactly("1 One OPEN", "2 Two PAID", "3 Three NEW");
      assertThat(stored()).as("the server sets the create date of an insert").allSatisfy(record -> assertThat(record.getValueInstant("createDate")).isAfter(Instant.parse("2020-01-01T00:00:00Z")));

      assertASaveIsRefused(TABLE, 2, "status", "CHANGED", "Status cannot be changed.");
      assertThat(rows()).containsExactly("1 One OPEN", "2 Two PAID", "3 Three NEW");
   }



   /*******************************************************************************
    ** A pet is created with its owner named in the request, as a screen that
    ** adds a pet to a person sends it; and a pet sent with a new person is
    ** created with the species it carries, and that person as its owner.  The
    ** owner of a pet is not changed afterwards.
    *******************************************************************************/
   @Test
   void aChildIsCreatedWithItsLinkToItsParentAndTheLinkIsNotChangedAfterwards() throws Exception
   {
      HttpResponse<String> created = Unirest.post(getBaseUrlAndPath() + "/table/pet")
         .multiPartContent().field("name", "Rex").field("species", "dog").field("ownerPersonId", "4").asString();
      assertThat(created.getStatus()).as(created.getBody()).isEqualTo(200);
      int petId = JsonUtils.toJSONObject(created.getBody()).getJSONObject("record").getJSONObject("values").getInt("id");
      assertThat(pets()).contains(petId + " Rex dog 4");

      HttpResponse<String> withItsParent = Unirest.post(getBaseUrlAndPath() + "/table/person")
         .header("X-QQQ-Association-Format", "record-v1")
         .field("firstName", "Pet").field("lastName", "Owner").field("email", "pet.owner@example.com")
         .field("associations", """
            {"pets": [{"values": {"name": "Fido", "species": "cat"}}]}""")
         .asString();
      assertThat(withItsParent.getStatus()).as(withItsParent.getBody()).isEqualTo(200);
      int personId = JsonUtils.toJSONObject(withItsParent.getBody()).getJSONObject("record").getJSONObject("values").getInt("id");
      assertThat(pets()).anyMatch(pet -> pet.endsWith(" Fido cat " + personId));

      assertASaveIsRefused("pet", petId, "ownerPersonId", "5", "cannot be changed.");
      assertThat(pets()).contains(petId + " Rex dog 4");
   }



   /*******************************************************************************
    ** A copy is a create that carries the values of the record it was made from,
    ** the ones that are not editable among them: it is stored with them.  The
    ** copy is then held to the rule as any other record.
    *******************************************************************************/
   @Test
   void aCopyIsCreatedWithTheValuesOfItsSource() throws Exception
   {
      seed();
      QRecord source = stored().get(0);

      HttpResponse<String> copy = Unirest.post(getBaseUrlAndPath() + "/table/" + TABLE).multiPartContent()
         .field("name", source.getValueString("name")).field("status", source.getValueString("status"))
         .field("createDate", source.getValueInstant("createDate").toString()).field("modifyDate", source.getValueInstant("modifyDate").toString()).asString();
      assertThat(copy.getStatus()).as(copy.getBody()).isEqualTo(200);
      assertThat(rows()).containsExactly("1 One OPEN", "2 One OPEN");

      assertASaveIsRefused(TABLE, 2, "status", "CHANGED", "Status cannot be changed.");
      assertThat(rows()).containsExactly("1 One OPEN", "2 One OPEN");
   }



   /*******************************************************************************
    ** The name of an uploaded file is put in its field by the route: an upload
    ** is stored with its name though the file name field is not editable, on a
    ** create and on a save; and a person still cannot change the name by
    ** sending one.
    *******************************************************************************/
   @Test
   void anUploadSetsItsFileNameAndAPersonDoesNot() throws Exception
   {
      HttpResponse<String> save = Unirest.patch(getBaseUrlAndPath() + "/table/person/4")
         .field("photo", new ByteArrayInputStream("photo-bytes".getBytes(StandardCharsets.UTF_8)), "photo.png").asString();
      assertThat(save.getStatus()).as(save.getBody()).isEqualTo(200);
      assertThat(photoFileNameOf(4)).isEqualTo("photo.png");

      HttpResponse<String> create = Unirest.post(getBaseUrlAndPath() + "/table/person")
         .field("firstName", "Bobby").field("lastName", "Hull").field("email", "bobby@example.com")
         .field("photo", new ByteArrayInputStream("photo-bytes".getBytes(StandardCharsets.UTF_8)), "bobby.png").asString();
      assertThat(create.getStatus()).as(create.getBody()).isEqualTo(200);

      HttpResponse<String> named = Unirest.patch(getBaseUrlAndPath() + "/table/person/4").multiPartContent().field("photoFileName", "other.txt").asString();
      assertThat(named.getStatus()).as(named.getBody()).isEqualTo(400);
      assertThat(named.getBody()).contains("Photo File Name cannot be changed.");
      assertThat(photoFileNameOf(4)).isEqualTo("photo.png");
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private String photoFileNameOf(Integer id) throws Exception
   {
      String[] result = new String[1];
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         result[0] = new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_PERSON)).getRecords().stream()
            .filter(record -> id.equals(record.getValueInteger("id"))).findFirst().orElseThrow().getValueString("photoFileName"));
      return (result[0]);
   }



   /***************************************************************************
    ** A save of one field that is not editable is answered with 400 and a
    ** message that says so, without the value that was sent.
    ***************************************************************************/
   private void assertASaveIsRefused(String table, int id, String field, String value, String message)
   {
      HttpResponse<String> refused = Unirest.patch(getBaseUrlAndPath() + "/table/" + table + "/" + id).multiPartContent().field(field, value).asString();
      assertThat(refused.getStatus()).as(refused.getBody()).isEqualTo(400);
      assertThat(refused.getBody()).contains(message);
      assertThat(JsonUtils.toJSONObject(refused.getBody()).getJSONArray("fieldErrors").getJSONObject(0).getString("field")).isEqualTo(field);
   }



   /***************************************************************************
    ** Every pet, as "id name species owner", read as the system.
    ***************************************************************************/
   private List<String> pets() throws Exception
   {
      List<String> pets = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         new QueryAction().execute(new QueryInput(TestUtils.TABLE_NAME_PET)).getRecords()
            .forEach(record -> pets.add(record.getValue("id") + " " + record.getValueString("name") + " " + record.getValueString("species") + " " + record.getValue("ownerPersonId"))));
      return (pets);
   }



   /***************************************************************************
    ** One row, written by the system.
    ***************************************************************************/
   private void seed() throws Exception
   {
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
      {
         InsertInput insertInput = new InsertInput(TABLE);
         insertInput.setRecords(new ArrayList<>(List.of(new QRecord().withValue("id", 1).withValue("name", "One").withValue("status", "OPEN"))));
         new InsertAction().execute(insertInput).getRecords().forEach(record -> assertThat(record.getErrors()).isEmpty());
      });
   }



   /***************************************************************************
    **
    ***************************************************************************/
   private List<QRecord> stored() throws Exception
   {
      List<QRecord> records = new ArrayList<>();
      QContext.withTemporaryContext(new CapturedContext(serverQInstance, new QSystemUserSession()), () ->
         records.addAll(new QueryAction().execute(new QueryInput(TABLE)).getRecords()));
      return (records);
   }



   /***************************************************************************
    ** Every row, as "id name status", read as the system.
    ***************************************************************************/
   private List<String> rows() throws Exception
   {
      return (stored().stream().map(record -> record.getValue("id") + " " + record.getValueString("name") + " " + record.getValueString("status")).sorted().toList());
   }
}
