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
// SPDX-License-Identifier: Apache-2.0

package com.kingsrook.qqq.middleware.javalin.executors.utils;


import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;


/*******************************************************************************
 ** Output stream for a streamed download (report or export) that is generated
 ** by an async job while the request thread serves the other end of a pipe
 ** (Auth Review A-12).
 **
 ** <p>The request thread calls {@link #awaitStartOrFailure()} before it
 ** commits any download response header: it returns once the job writes its
 ** first byte (or finishes), and rethrows the job's exception when the job
 ** failed before writing anything - so an authentication or permission failure
 ** found while preparing the download is answered through the common 401 / 403
 ** error mapping, not as a 200 download.  A failure after streaming started
 ** only truncates the download: no exception message is ever written into the
 ** stream.</p>
 *******************************************************************************/
public class DownloadStreamGate extends FilterOutputStream
{
   private final CompletableFuture<Void> started = new CompletableFuture<>();



   /*******************************************************************************
    ** Gate the given stream (normally the writer end of a pipe).
    *******************************************************************************/
   public DownloadStreamGate(OutputStream out)
   {
      super(out);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void write(int b) throws IOException
   {
      started.complete(null);
      out.write(b);
   }



   /*******************************************************************************
    **
    *******************************************************************************/
   @Override
   public void write(byte[] b, int off, int len) throws IOException
   {
      if(len > 0)
      {
         started.complete(null);
      }
      out.write(b, off, len);
   }



   /*******************************************************************************
    ** Closing (the job finished) also opens the gate, after any recorded failure.
    *******************************************************************************/
   @Override
   public void close() throws IOException
   {
      started.complete(null);
      out.close();
   }



   /*******************************************************************************
    ** Record the job's failure.  When nothing was written yet, the waiting request
    ** thread rethrows it (and answers with an error status); otherwise streaming
    ** had started and the download is only truncated.
    **
    ** @return true when the failure happened before streaming started
    *******************************************************************************/
   public boolean fail(Exception exception)
   {
      return (started.completeExceptionally(exception));
   }



   /*******************************************************************************
    ** Whether streaming has started (or the job finished).
    *******************************************************************************/
   public boolean hasStarted()
   {
      return (started.isDone() && !started.isCompletedExceptionally());
   }



   /*******************************************************************************
    ** Block until the job writes its first byte or finishes; rethrow the job's
    ** exception when it failed before writing anything.
    *******************************************************************************/
   public void awaitStartOrFailure() throws Exception
   {
      try
      {
         started.get();
      }
      catch(ExecutionException e)
      {
         if(e.getCause() instanceof Exception cause)
         {
            throw (cause);
         }
         throw (e);
      }
      catch(InterruptedException e)
      {
         Thread.currentThread().interrupt();
         throw (e);
      }
   }
}
