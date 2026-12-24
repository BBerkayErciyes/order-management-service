package com.berkay.ordermanagementservice;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

final class Concurrently
{
    private Concurrently()
    {
    }

    /** Starts all calls at the same moment and returns what each one threw, or null if it succeeded. */
    static List<Throwable> run(int calls, IntConsumer action) throws Exception
    {
        ExecutorService pool = Executors.newFixedThreadPool(calls);
        CyclicBarrier start = new CyclicBarrier(calls);
        try
        {
            List<Future<Throwable>> futures = new ArrayList<>();
            for (int i = 0; i < calls; i++)
            {
                int n = i;
                futures.add(pool.submit(() ->
                {
                    start.await(10, TimeUnit.SECONDS);
                    try
                    {
                        action.accept(n);
                        return null;
                    }
                    catch (RuntimeException e)
                    {
                        return e;
                    }
                }));
            }
            List<Throwable> results = new ArrayList<>();
            for (Future<Throwable> future : futures)
            {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        }
        finally
        {
            pool.shutdownNow();
        }
    }
}
