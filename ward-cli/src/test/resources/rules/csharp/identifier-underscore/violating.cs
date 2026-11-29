public class Bad_Class
{
    public void do_work()
    {
    }

    public int Total_Count { get; set; }
}

public enum Stage
{
    Stage0_Draft,
    Stage0_Published,
}

public class Holder
{
    protected class Guarded_Part
    {
        public void inner_work()
        {
        }
    }
}
