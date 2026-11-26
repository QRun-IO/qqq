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

package com.kingsrook.qqq.backend.core.actions.processes;


import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.kingsrook.qqq.backend.core.logging.QLogger;
import com.kingsrook.qqq.backend.core.model.metadata.code.QCodeReference;
import com.kingsrook.qqq.backend.core.model.metadata.fields.QFieldMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QProcessMetaData;
import com.kingsrook.qqq.backend.core.model.metadata.processes.QStepMetaData;
import com.kingsrook.qqq.backend.core.processes.implementations.etl.streamedwithfrontend.StreamedETLWithFrontendProcess;
import static com.kingsrook.qqq.backend.core.logging.LogUtils.logPair;


/*******************************************************************************
 ** The inputs of a process that are the process's own to set.
 **
 ** A process says an input is configured by the server by marking it not
 ** editable.  A person's request does not set one: RunProcessAction refuses a
 ** request that carries one, when a process is started and at each step.
 **
 ** Values that reach a process another way do not set one either: the values a
 ** background job is launched with, and the values a stored job is run with.
 ** There, what was given for such an input is left out and what the process
 ** declares for it is put in its place ({@link #asDeclared}), so a launch that
 ** sends back the values a run already holds does its work, on the tables of
 ** the process.
 **
 ** Two more kinds of input are the process's own there, whatever a process says
 ** of their editability:
 **
 ** - the table a streamed process reads from and the table it writes to,
 **   whether a process declares them or not (its steps read them from the values
 **   of the run), unless it declares them as inputs a request may set;
 ** - an input the process declares a code reference for: the code a process
 **   runs is its own (a job stores no code reference; the steps that declare
 **   them supply them when the job runs).
 *******************************************************************************/
public final class ServerConfiguredProcessInputs
{
   private static final QLogger LOG = QLogger.getLogger(ServerConfiguredProcessInputs.class);

   private static final Set<String> TABLES_OF_A_STREAMED_PROCESS = Set.of(StreamedETLWithFrontendProcess.FIELD_SOURCE_TABLE, StreamedETLWithFrontendProcess.FIELD_DESTINATION_TABLE);



   /*******************************************************************************
    ** private constructor - static utility class.
    *******************************************************************************/
   private ServerConfiguredProcessInputs()
   {
   }



   /*******************************************************************************
    ** The names of the inputs of a process that values from outside a person's
    ** request do not set: the ones any of its steps declares not editable, the
    ** ones a step declares a code reference for, and the tables of a streamed
    ** process unless a step declares them as an editable input.
    *******************************************************************************/
   public static Set<String> namesOf(QProcessMetaData process)
   {
      Set<String> names    = new LinkedHashSet<>();
      Set<String> editable = new HashSet<>();
      for(QFieldMetaData field : inputFieldsOfEveryStep(process))
      {
         if(!field.getIsEditable() || field.getDefaultValue() instanceof QCodeReference)
         {
            names.add(field.getName());
         }
         else
         {
            editable.add(field.getName());
         }
      }

      for(String name : TABLES_OF_A_STREAMED_PROCESS)
      {
         if(!editable.contains(name))
         {
            names.add(name);
         }
      }
      return (names);
   }



   /*******************************************************************************
    ** These values as a process takes them from outside a person's request: for
    ** each input that is the process's own ({@link #namesOf}), what was given is
    ** left out, and what the process declares for it (if it declares a value) is
    ** put in its place.  Every other value is kept.  The map that is given is
    ** not changed.
    **
    ** @param process the process the values are for; none, and the values are
    ** returned as they are
    ** @param values the values that were given; may be null
    *******************************************************************************/
   public static Map<String, Serializable> asDeclared(QProcessMetaData process, Map<String, Serializable> values)
   {
      Map<String, Serializable> rs = new LinkedHashMap<>();
      if(values != null)
      {
         rs.putAll(values);
      }
      if(process == null || rs.isEmpty())
      {
         return (rs);
      }

      for(String name : namesOf(process))
      {
         if(!rs.containsKey(name))
         {
            continue;
         }

         Serializable given    = rs.remove(name);
         Serializable declared = declaredValueOf(process, name);
         if(declared != null)
         {
            rs.put(name, declared);
         }
         if(given != null && !(declared instanceof QCodeReference) && !String.valueOf(given).equals(String.valueOf(declared)))
         {
            ///////////////////////////////////////////////////////////////////////
            // the name, never the value: it is what a caller sent, unexamined  //
            ///////////////////////////////////////////////////////////////////////
            LOG.info("A value given for a process input that is configured by the server was not used", logPair("processName", process.getName()), logPair("input", name));
         }
      }
      return (rs);
   }



   /*******************************************************************************
    ** What a process declares for an input: the first default value a step gives
    ** it, in the order of the steps; null if none does.
    *******************************************************************************/
   public static Serializable declaredValueOf(QProcessMetaData process, String name)
   {
      for(QFieldMetaData field : inputFieldsOfEveryStep(process))
      {
         if(name.equals(field.getName()) && field.getDefaultValue() != null)
         {
            return (field.getDefaultValue());
         }
      }
      return (null);
   }



   /*******************************************************************************
    ** The input fields of every step of a process (the steps of its list, then
    ** any others it has), each as its step declares it: a name is here once for
    ** each step that declares it.
    *******************************************************************************/
   private static List<QFieldMetaData> inputFieldsOfEveryStep(QProcessMetaData process)
   {
      List<QFieldMetaData> fields = new ArrayList<>();
      if(process == null)
      {
         return (fields);
      }

      Set<QStepMetaData> steps = new LinkedHashSet<>();
      addAll(steps, process.getStepList());
      addAll(steps, process.getAllSteps() == null ? null : process.getAllSteps().values());
      for(QStepMetaData step : steps)
      {
         List<QFieldMetaData> inputFields = step.getInputFields();
         if(inputFields != null)
         {
            for(QFieldMetaData field : inputFields)
            {
               if(field != null && field.getName() != null)
               {
                  fields.add(field);
               }
            }
         }
      }
      return (fields);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   private static void addAll(Set<QStepMetaData> steps, Collection<QStepMetaData> more)
   {
      if(more != null)
      {
         for(QStepMetaData step : more)
         {
            if(step != null)
            {
               steps.add(step);
            }
         }
      }
   }

}
