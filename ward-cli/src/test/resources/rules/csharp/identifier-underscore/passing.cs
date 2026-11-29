public class GoodClass
{
    public void DoWork(int localValue)
    {
    }

    public int TotalCount { get; set; }
}

internal class AddFlows_After
{
    public void Do_Work()
    {
    }
}

internal enum Hidden_Stage
{
    Stage0_Draft,
}

public class Container
{
    private void do_work()
    {
    }

    private class Private_Part
    {
        public void inner_work()
        {
        }

        public enum Deep_Stage
        {
            Stage0_Draft,
        }
    }

    internal int Total_Count { get; set; }
}
