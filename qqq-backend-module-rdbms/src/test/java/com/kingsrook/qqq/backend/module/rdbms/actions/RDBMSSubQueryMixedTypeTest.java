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

package com.kingsrook.qqq.backend.module.rdbms.actions;


import com.kingsrook.qqq.backend.core.actions.tables.CountAction;
import com.kingsrook.qqq.backend.core.context.QContext;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QCriteriaOperator;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QQueryFilter;
import com.kingsrook.qqq.backend.core.model.actions.tables.query.QSubQuery;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;


/*******************************************************************************
 ** A sub-query whose selected field and outer field differ in type, executed on
 ** H2: integer, long and string keys against an association table that keeps
 ** the keys of any table as text, and string keys against number columns.
 *******************************************************************************/
public class RDBMSSubQueryMixedTypeTest extends RDBMSSubQueryMixedTypeFixture
{

   /*******************************************************************************
    ** An integer key and a long key are compared with the text key as text, on
    ** the outer side; a string key is compared as it always was.
    *******************************************************************************/
   @Test
   void testNumberKeysAgainstATextColumn() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(TICKET)))).containsExactly("1");
      assertThat(lastWhere()).isEqualTo("(CAST(`mx_ticket`.`id` AS VARCHAR(20)) IN (SELECT `mx_link`.`recordid` FROM `mx_link` AS `mx_link`"
         + " WHERE ((`mx_link`.`tag` = ?) AND (`mx_link`.`tablename` = ?)) AND (((`mx_link`.`tenant` IN (?))))))");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(lastWhere()).startsWith("(CAST(`mx_ticket`.`id` AS VARCHAR(20)) NOT IN (SELECT `mx_link`.`recordid` FROM ");

      ////////////////////////////////////////////////////////////////////////////////////
      // the long key next to the linked one differs from it only beyond 2^53: compared //
      // as text it is not a match, where a comparison as floating point says it is     //
      ////////////////////////////////////////////////////////////////////////////////////
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, urgentLinks(LEDGER)))).containsExactly("1");
      assertThat(lastWhere()).startsWith("(CAST(`mx_ledger`.`id` AS VARCHAR(20)) IN (SELECT `mx_link`.`recordid` FROM ");
      assertThat(ids(LEDGER, in(QCriteriaOperator.NOT_IN, urgentLinks(LEDGER)))).containsExactlyInAnyOrder("2", BIG_KEY);

      assertThat(ids(ASSET, in(QCriteriaOperator.IN, urgentLinks(ASSET)))).containsExactlyInAnyOrder("1", "A-7");
      assertThat(lastWhere()).startsWith("(`mx_asset`.`id` IN (SELECT `mx_link`.`recordid` FROM ");
      assertThat(ids(ASSET, in(QCriteriaOperator.NOT_IN, urgentLinks(ASSET)))).containsExactly("2");
   }



   /*******************************************************************************
    ** A sub-query that is not narrowed to one table returns keys that are not
    ** numbers; they match no number key (not even 0), and are no error.
    *******************************************************************************/
   @Test
   void testTextThatIsNotANumberIsNotAnError() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactly("1");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(null)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactly("1");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, urgentLinks(null)))).containsExactlyInAnyOrder("1", "A-7");
      assertThat(CountAction.execute(TICKET, in(QCriteriaOperator.IN, urgentLinks(null)))).isEqualTo(1);
   }



   /*******************************************************************************
    ** A string key against an integer and a long column: the selected number is
    ** the side rendered as text.
    *******************************************************************************/
   @Test
   void testStringKeyAgainstNumberColumns() throws Exception
   {
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(`mx_asset`.`id` IN (SELECT CAST(`mx_numbered`.`intref` AS VARCHAR(20)) FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
      assertThat(ids(ASSET, in(QCriteriaOperator.NOT_IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactly("A-7");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "longref", null)))).containsExactly("1");
      assertThat(lastWhere()).isEqualTo("(`mx_asset`.`id` IN (SELECT CAST(`mx_numbered`.`longref` AS VARCHAR(20)) FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** Fields of one type, and two number types, are rendered exactly as before
    ** this cast existed: these are the statements the previous version built.
    *******************************************************************************/
   @Test
   void testComparableTypesAreUnchanged() throws Exception
   {
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", new QQueryFilter().withCriteria("id", QCriteriaOperator.GREATER_THAN, 0)))))
         .containsExactlyInAnyOrder("1", "2");
      assertThat(lastStatement()).isEqualTo("SELECT `mx_ticket`.`id`, `mx_ticket`.`name` FROM `mx_ticket` AS `mx_ticket`"
         + " WHERE (`mx_ticket`.`id` IN (SELECT `mx_numbered`.`intref` FROM `mx_numbered` AS `mx_numbered` WHERE (`mx_numbered`.`id` > ?)))");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, new QSubQuery(NUMBERED, "longref", null)))).containsExactlyInAnyOrder("0", "2", "3");
      assertThat(lastWhere()).isEqualTo("(`mx_ticket`.`id` NOT IN (SELECT `mx_numbered`.`longref` FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
      assertThat(ids(LEDGER, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "intref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(`mx_ledger`.`id` IN (SELECT `mx_numbered`.`intref` FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
      assertThat(ids(ASSET, in(QCriteriaOperator.IN, new QSubQuery(NUMBERED, "textref", null)))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(`mx_asset`.`id` IN (SELECT `mx_numbered`.`textref` FROM `mx_numbered` AS `mx_numbered` WHERE 1 = 1))");
   }



   /*******************************************************************************
    ** A sub-query in a sub-query (each level compares a number with text), a
    ** sub-query under OR, and the record security lock of the inner table.
    *******************************************************************************/
   @Test
   void testNestedOrAndSecurity() throws Exception
   {
      QSubQuery linksNamedByNumbered = new QSubQuery(LINK, "recordid", new QQueryFilter()
         .withCriteria("tablename", QCriteriaOperator.EQUALS, TICKET)
         .withCriteria("id", QCriteriaOperator.IN, new QSubQuery(NUMBERED, "textref", new QQueryFilter().withCriteria("intref", QCriteriaOperator.GREATER_THAN, 0))));
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, linksNamedByNumbered))).containsExactlyInAnyOrder("1", "2");
      assertThat(lastWhere()).isEqualTo("(CAST(`mx_ticket`.`id` AS VARCHAR(20)) IN (SELECT `mx_link`.`recordid` FROM `mx_link` AS `mx_link`"
         + " WHERE ((`mx_link`.`tablename` = ?) AND (CAST(`mx_link`.`id` AS VARCHAR(20)) IN (SELECT `mx_numbered`.`textref` FROM `mx_numbered` AS `mx_numbered`"
         + " WHERE (`mx_numbered`.`intref` > ?)))) AND (((`mx_link`.`tenant` IN (?))))))");

      QQueryFilter thirdOrUrgent = new QQueryFilter().withBooleanOperator(QQueryFilter.BooleanOperator.OR)
         .withCriteria("name", QCriteriaOperator.EQUALS, "Third")
         .withSubFilter(in(QCriteriaOperator.IN, urgentLinks(TICKET)));
      assertThat(ids(TICKET, thirdOrUrgent)).containsExactlyInAnyOrder("1", "3");
      assertThat(lastWhere()).startsWith("((`mx_ticket`.`name` = ?)) OR ((CAST(`mx_ticket`.`id` AS VARCHAR(20)) IN (SELECT `mx_link`.`recordid` FROM ");

      QContext.getQSession().withSecurityKeyValue("mxTenant", 2);
      assertThat(ids(TICKET, in(QCriteriaOperator.IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("1", "3");
      assertThat(ids(TICKET, in(QCriteriaOperator.NOT_IN, urgentLinks(TICKET)))).containsExactlyInAnyOrder("0", "2");
   }
}
