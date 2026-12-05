package cfevolution.gui.executable;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import javax.swing.SwingUtilities;

/**
 * A FlowLayout that asks for the height its rows really take at the width it is
 * given, so buttons that do not fit on one line go onto the next instead of
 * being cut off (Hrvoje, 2026-12-05: the Liveries view buttons disappeared when
 * the picture side was made narrow). A plain FlowLayout always asks for one row.
 */
final class WrapLayout extends FlowLayout
{
    WrapLayout(int align, int hgap, int vgap)
    {
        super(align, hgap, vgap);
    }

    public Dimension preferredLayoutSize(Container target)
    {
        return size(target, true);
    }

    public Dimension minimumLayoutSize(Container target)
    {
        Dimension d = size(target, false);
        d.width -= getHgap() + 1;
        return d;
    }

    /** The width the last extra layout was asked for at (one layout manager per container). */
    private int askedAt = -1;

    /** Lays out the rows; when they need more height than the container has, asks once (per width) for another layout. */
    public void layoutContainer(final Container target)
    {
        super.layoutContainer(target);
        int width = target.getSize().width;
        if (width > 0 && width != askedAt && size(target, true).height > target.getSize().height)
        {
            askedAt = width;
            SwingUtilities.invokeLater(new Runnable() {
                public void run() { target.revalidate(); }
            });
        }
    }

    private Dimension size(Container target, boolean preferred)
    {
        synchronized (target.getTreeLock())
        {
            // the width available: the container's own, or its parent's while it has none yet
            int width = target.getSize().width;
            Container c = target;
            while (width == 0 && c.getParent() != null)
            {
                c = c.getParent();
                width = c.getSize().width;
            }
            if (width == 0)
                width = Integer.MAX_VALUE;
            Insets in = target.getInsets();
            int hgap = getHgap(), vgap = getVgap();
            int max = width - (in.left + in.right + hgap * 2);

            Dimension d = new Dimension(0, 0);
            int rowWidth = 0, rowHeight = 0;
            for (int i = 0; i < target.getComponentCount(); i++)
            {
                Component m = target.getComponent(i);
                if (!m.isVisible())
                    continue;
                Dimension s = preferred ? m.getPreferredSize() : m.getMinimumSize();
                if (rowWidth + s.width > max && rowWidth > 0)
                {
                    add(d, rowWidth, rowHeight);
                    rowWidth = 0;
                    rowHeight = 0;
                }
                if (rowWidth != 0)
                    rowWidth += hgap;
                rowWidth += s.width;
                rowHeight = Math.max(rowHeight, s.height);
            }
            add(d, rowWidth, rowHeight);
            d.width += in.left + in.right + hgap * 2;
            d.height += in.top + in.bottom + vgap * 2;
            return d;
        }
    }

    private void add(Dimension d, int rowWidth, int rowHeight)
    {
        d.width = Math.max(d.width, rowWidth);
        if (d.height > 0)
            d.height += getVgap();
        d.height += rowHeight;
    }
}
